package com.example.pms.task.integration;

import com.example.pms.auth.dto.*;
import com.example.pms.auth.service.AuthService;
import com.example.pms.project.dto.CreateProjectRequest;
import com.example.pms.tenant.entity.TenantMembership;
import com.example.pms.tenant.entity.TenantRole;
import com.example.pms.tenant.repository.TenantMembershipRepository;
import com.example.pms.user.repository.AppUserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@SpringBootTest
@AutoConfigureMockMvc
class TaskConcurrencyIntegrationTest {
    private static final int ROUNDS = 20;

    @Autowired private MockMvc mockMvc;
    @Autowired private AuthService authService;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TenantMembershipRepository membershipRepository;
    @Autowired private AppUserRepository userRepository;
    @Autowired private MeterRegistry meterRegistry;

    private record Session(String token, Long tenantId, Long userId) { }
    private record Attempt(int status, long elapsedNanos, String body) { }

    @Test
    void concurrentUpdatesRejectOneStaleWriterAndMeasureConflictRateAndP95() throws Exception {
        Session owner = createTenant("task-race-owner@example.com", "Race Organisation");
        Session secondUser = createTenant("task-race-admin@example.com", "Second Organisation");
        TenantMembership ownerMembership = membershipRepository
                .findByUser_IdAndTenant_Id(owner.userId(), owner.tenantId()).orElseThrow();
        membershipRepository.save(new TenantMembership(
                userRepository.findById(secondUser.userId()).orElseThrow(),
                ownerMembership.getTenant(), TenantRole.ADMIN));
        String secondToken = selectTenant("task-race-admin@example.com", owner.tenantId());

        Long projectId = createProject(owner.token(), "Concurrent Updates");
        String taskJson = mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Initial title\"}"))
                .andReturn().getResponse().getContentAsString();
        var initialTask = objectMapper.readTree(taskJson);
        long taskId = initialTask.get("id").asLong();
        long version = initialTask.get("version").asLong();

        double attemptsBefore = meterRegistry.counter("pms.tasks.update.attempts").count();
        double conflictsBefore = meterRegistry.counter("pms.tasks.update.conflicts").count();
        long timerCountBefore = meterRegistry.timer("pms.tasks.update.duration").count();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        List<Long> latencies = new ArrayList<>(ROUNDS * 2);
        int rejectedWrites = 0;

        try {
            for (int round = 0; round < ROUNDS; round++) {
                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch start = new CountDownLatch(1);
                long submittedVersion = version;
                Future<Attempt> first = executor.submit(() -> update(
                        owner.token(), taskId, submittedVersion, "Owner edit " + submittedVersion, ready, start));
                Future<Attempt> second = executor.submit(() -> update(
                        secondToken, taskId, submittedVersion, "Admin edit " + submittedVersion, ready, start));

                ready.await();
                start.countDown();
                Attempt firstResult = first.get();
                Attempt secondResult = second.get();
                List<Attempt> results = List.of(firstResult, secondResult);
                long successes = results.stream().filter(result -> result.status() == 200).count();
                List<Attempt> conflicts = results.stream().filter(result -> result.status() == 409).toList();
                assertThat(successes).isEqualTo(1);
                assertThat(conflicts).hasSize(1);
                assertThat(conflicts.get(0).body()).contains("Reload the task and retry");
                assertThat(results).allSatisfy(result -> latencies.add(result.elapsedNanos()));
                rejectedWrites++;
                version++;
            }
        } finally {
            executor.shutdownNow();
        }

        latencies.sort(Comparator.naturalOrder());
        long p95Nanos = latencies.get((int) Math.ceil(latencies.size() * 0.95) - 1);
        double conflictRate = (double) rejectedWrites / (ROUNDS * 2);

        assertThat(conflictRate).isEqualTo(0.5);
        assertThat(p95Nanos).isPositive();
        assertThat(meterRegistry.counter("pms.tasks.update.attempts").count() - attemptsBefore)
                .isEqualTo(ROUNDS * 2);
        assertThat(meterRegistry.counter("pms.tasks.update.conflicts").count() - conflictsBefore)
                .isEqualTo(ROUNDS);
        assertThat(meterRegistry.timer("pms.tasks.update.duration").count() - timerCountBefore)
                .isEqualTo(ROUNDS * 2);

        System.out.printf(Locale.ROOT,
                "Concurrent task update measurement: rounds=%d attempts=%d conflicts=%d conflictRate=%.1f%% p95Latency=%.2fms%n",
                ROUNDS, ROUNDS * 2, rejectedWrites, conflictRate * 100, p95Nanos / 1_000_000.0);
    }

    private Attempt update(String token, Long taskId, long version, String title,
                           CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        start.await();
        long startedAt = System.nanoTime();
        var response = mockMvc.perform(put("/api/tasks/{id}", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"%s\",\"version\":%d}".formatted(title, version)))
                .andReturn().getResponse();
        return new Attempt(response.getStatus(), System.nanoTime() - startedAt, response.getContentAsString());
    }

    private Session createTenant(String email, String organisation) throws Exception {
        String password = "StrongPassword123";
        authService.register(new RegisterRequest(email, password, organisation));
        AuthResponse login = authService.login(new LoginRequest(email, password));
        Long tenantId = login.tenants().get(0).tenantId();
        String token = selectTenantUsingIdentityToken(login.accessToken(), tenantId);
        return new Session(token, tenantId, userRepository.findByEmail(email).orElseThrow().getId());
    }

    private String selectTenant(String email, Long tenantId) throws Exception {
        AuthResponse login = authService.login(new LoginRequest(email, "StrongPassword123"));
        return selectTenantUsingIdentityToken(login.accessToken(), tenantId);
    }

    private String selectTenantUsingIdentityToken(String identityToken, Long tenantId) throws Exception {
        String response = mockMvc.perform(post("/api/auth/select-tenant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + identityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SelectTenantRequest(tenantId))))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(response, TenantSelectionResponse.class).accessToken();
    }

    private Long createProject(String token, String name) throws Exception {
        String response = mockMvc.perform(post("/api/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateProjectRequest(name))))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }
}

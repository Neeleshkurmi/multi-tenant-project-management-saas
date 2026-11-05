package com.example.pms.tenant.integration;

import com.example.pms.auth.dto.AuthResponse;
import com.example.pms.auth.dto.LoginRequest;
import com.example.pms.auth.dto.RegisterRequest;
import com.example.pms.auth.dto.SelectTenantRequest;
import com.example.pms.auth.dto.TenantSelectionResponse;
import com.example.pms.auth.service.AuthService;
import com.example.pms.tenant.entity.TenantInvitationStatus;
import com.example.pms.tenant.entity.TenantRole;
import com.example.pms.tenant.repository.TenantInvitationRepository;
import com.example.pms.tenant.repository.TenantMembershipRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ConcurrentLinkedQueue;

@SpringBootTest
@AutoConfigureMockMvc
class TenantInvitationIntegrationTest {

    private static final String PASSWORD = "StrongPassword123";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AuthService authService;
    @Autowired private TenantInvitationRepository invitationRepository;
    @Autowired private TenantMembershipRepository membershipRepository;

    @Test
    void ownerCanInviteUserAndInviteeAcceptsWithUnscopedIdentityToken() throws Exception {
        Account owner = register("owner-invite@example.com", "Owner Org");
        Account invitee = register("invitee@example.com", "Invitee Org");
        String ownerToken = scopedToken(owner.email());

        String response = mockMvc.perform(post("/api/tenant-invitations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"invitee@example.com","role":"MEMBER"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        JsonNode created = objectMapper.readTree(response);
        long invitationId = created.get("invitationId").asLong();
        String invitationToken = created.get("invitationToken").asText();
        assertThat(invitationToken).isNotBlank();

        AuthResponse inviteeLogin = authService.login(
                new LoginRequest(invitee.email(), PASSWORD));
        mockMvc.perform(post("/api/tenant-invitations/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(inviteeLogin.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("token", invitationToken))))
                .andExpect(status().isNoContent());

        assertThat(membershipRepository.findByUser_IdAndTenant_Id(
                invitee.userId(), owner.tenantId())).isPresent();
        assertThat(invitationRepository.findById(invitationId).orElseThrow().getStatus())
                .isEqualTo(TenantInvitationStatus.ACCEPTED);
    }

    @Test
    void inviteeCannotAcceptInvitationForDifferentEmail() throws Exception {
        Account owner = register("owner-email-check@example.com", "Owner Org");
        Account invitee = register("wrong-email@example.com", "Other Org");
        String ownerToken = scopedToken(owner.email());
        String response = createInvitation(ownerToken, "someone-else@example.com", TenantRole.MEMBER);
        String invitationToken = objectMapper.readTree(response).get("invitationToken").asText();
        AuthResponse inviteeLogin = authService.login(
                new LoginRequest(invitee.email(), PASSWORD));

        mockMvc.perform(post("/api/tenant-invitations/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(inviteeLogin.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tokenBody(invitationToken)))
                .andExpect(status().isForbidden());

        assertThat(membershipRepository.findByUser_IdAndTenant_Id(
                invitee.userId(), owner.tenantId())).isEmpty();
    }

    @Test
    void ownerCanListAndRevokeInvitations() throws Exception {
        Account owner = register("owner-list-revoke@example.com", "List Org");
        String token = scopedToken(owner.email());
        String created = createInvitation(token, "list-invitee@example.com", TenantRole.MEMBER);
        long invitationId = objectMapper.readTree(created).get("invitationId").asLong();

        mockMvc.perform(get("/api/tenant-invitations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("tenantId", owner.tenantId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].invitedEmail").value("list-invitee@example.com"));

        mockMvc.perform(get("/api/tenant-invitations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .param("tenantId", "999999"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/tenant-invitations/{id}", invitationId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());

        assertThat(invitationRepository.findById(invitationId).orElseThrow().getStatus())
                .isEqualTo(TenantInvitationStatus.REVOKED);
    }

    @Test
    void memberCannotCreateListOrRevokeInvitations() throws Exception {
        Account owner = register("owner-member-case@example.com", "Owner Org");
        Account member = register("member-case@example.com", "Member Org");
        String ownerToken = scopedToken(owner.email());
        String response = createInvitation(ownerToken, member.email(), TenantRole.MEMBER);
        String invitationToken = objectMapper.readTree(response).get("invitationToken").asText();
        AuthResponse memberLogin = authService.login(new LoginRequest(member.email(), PASSWORD));
        accept(memberLogin.accessToken(), invitationToken).andExpect(status().isNoContent());
        String memberOwnerTenantToken = scopedToken(member.email(), owner.tenantId());

        String target = createInvitation(ownerToken, "target@example.com", TenantRole.MEMBER);
        long targetId = objectMapper.readTree(target).get("invitationId").asLong();

        mockMvc.perform(post("/api/tenant-invitations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(memberOwnerTenantToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"another@example.com","role":"MEMBER"}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/tenant-invitations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(memberOwnerTenantToken))
                        .param("tenantId", owner.tenantId().toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/tenant-invitations/{id}", targetId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(memberOwnerTenantToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void acceptingAlreadyAcceptedInvitationReturnsBadRequest() throws Exception {
        Account owner = register("owner-once@example.com", "Owner Org");
        Account invitee = register("invitee-once@example.com", "Invitee Org");
        String response = createInvitation(scopedToken(owner.email()), invitee.email(), TenantRole.MEMBER);
        String invitationToken = objectMapper.readTree(response).get("invitationToken").asText();
        AuthResponse inviteeLogin = authService.login(
                new LoginRequest(invitee.email(), PASSWORD));

        accept(inviteeLogin.accessToken(), invitationToken).andExpect(status().isNoContent());
        accept(inviteeLogin.accessToken(), invitationToken).andExpect(status().isBadRequest());
    }

    @Test
    void expiredInvitationReturnsGone() throws Exception {
        Account owner = register("owner-expired@example.com", "Owner Org");
        Account invitee = register("invitee-expired@example.com", "Invitee Org");
        String response = createInvitation(scopedToken(owner.email()), invitee.email(), TenantRole.MEMBER);
        JsonNode created = objectMapper.readTree(response);
        String invitationToken = created.get("invitationToken").asText();
        var invitation = invitationRepository.findById(
                created.get("invitationId").asLong()).orElseThrow();
        invitation.setExpiresAtForTesting(java.time.Instant.now().minusSeconds(3600));
        invitationRepository.saveAndFlush(invitation);

        AuthResponse inviteeLogin = authService.login(
                new LoginRequest(invitee.email(), PASSWORD));
        accept(inviteeLogin.accessToken(), invitationToken)
                .andExpect(status().isGone());
        assertThat(invitationRepository.findById(invitation.getId()).orElseThrow().getStatus())
                .isEqualTo(TenantInvitationStatus.EXPIRED);
    }

    @Test
    void tenantScopedTokenIsRequired() throws Exception {
        Account user = register("unscoped-invite@example.com", "Unscoped Org");
        AuthResponse login = authService.login(new LoginRequest(user.email(), PASSWORD));

        mockMvc.perform(get("/api/tenant-invitations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(login.accessToken()))
                        .param("tenantId", user.tenantId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void acceptanceUsesInvitationTokenRatherThanSelectedTenant() throws Exception {
        Account owner = register("owner-cross-accept@example.com", "Invited Org");
        Account invitee = register("invitee-cross-accept@example.com", "Personal Org");
        Account unrelatedOwner = register("unrelated-cross-accept@example.com", "Other Org");
        String response = createInvitation(
                scopedToken(owner.email()), invitee.email(), TenantRole.MEMBER);
        String invitationToken = objectMapper.readTree(response).get("invitationToken").asText();

        AuthResponse inviteeLogin = authService.login(
                new LoginRequest(invitee.email(), PASSWORD));
        accept(inviteeLogin.accessToken(), invitationToken)
                .andExpect(status().isNoContent());
        assertThat(membershipRepository.findByUser_IdAndTenant_Id(
                invitee.userId(), owner.tenantId())).isPresent();
    }

    @Test
    void concurrentInvitationCreationLeavesOnlyOnePendingInvitation() throws Exception {
        Account owner = register("owner-concurrent-http@example.com", "Concurrent Org");
        String token = scopedToken(owner.email());
        var start = new CountDownLatch(1);
        var successes = new AtomicInteger();
        var duplicateRejections = new AtomicInteger();
        var errors = new ConcurrentLinkedQueue<String>();
        var executor = Executors.newFixedThreadPool(2);

        try {
            Callable<Void> create = () -> {
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting to start");
                }
                try {
                    var result = mockMvc.perform(post("/api/tenant-invitations")
                                    .header(HttpHeaders.AUTHORIZATION, bearer(token))
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content("""
                                            {"email":"concurrent-http@example.com","role":"MEMBER"}
                                            """))
                            .andReturn();
                    int status = result.getResponse().getStatus();
                    if (status == 201) {
                        successes.incrementAndGet();
                    } else if (status == 400 && result.getResponse().getContentAsString()
                            .contains("A pending invitation already exists for this email")) {
                        duplicateRejections.incrementAndGet();
                    } else {
                        errors.add("Unexpected HTTP " + status + ": "
                                + result.getResponse().getContentAsString());
                    }
                } catch (Throwable failure) {
                    errors.add(failure.toString());
                }
                return null;
            };

            var first = executor.submit(create);
            var second = executor.submit(create);
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(errors).withFailMessage("Concurrent HTTP create errors: %s", errors).isEmpty();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(duplicateRejections.get()).isEqualTo(1);
        assertThat(invitationRepository.findAllByTenant_IdAndStatus(
                owner.tenantId(), TenantInvitationStatus.PENDING))
                .filteredOn(invitation -> invitation.getInvitedEmail()
                        .equals("concurrent-http@example.com"))
                .hasSize(1);
    }

    private String createInvitation(String token, String email, TenantRole role) throws Exception {
        return mockMvc.perform(post("/api/tenant-invitations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("email", email, "role", role.name()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private org.springframework.test.web.servlet.ResultActions accept(
            String scopedToken, String invitationToken) throws Exception {
        return mockMvc.perform(post("/api/tenant-invitations/accept")
                .header(HttpHeaders.AUTHORIZATION, bearer(scopedToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(tokenBody(invitationToken)));
    }

    private String tokenBody(String token) throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of("token", token));
    }

    private String scopedToken(String email) throws Exception {
        AuthResponse login = authService.login(new LoginRequest(email, PASSWORD));
        Long tenantId = login.tenants().get(0).tenantId();
        return selectTenantToken(login, tenantId);
    }

    private String scopedToken(String email, Long tenantId) throws Exception {
        AuthResponse login = authService.login(new LoginRequest(email, PASSWORD));
        return selectTenantToken(login, tenantId);
    }

    private String selectTenantToken(AuthResponse login, Long tenantId) throws Exception {
        String selectionResponse = mockMvc.perform(post("/api/auth/select-tenant")
                        .header(HttpHeaders.AUTHORIZATION, bearer(login.accessToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SelectTenantRequest(tenantId))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readValue(selectionResponse, TenantSelectionResponse.class).accessToken();
    }

    private Account register(String email, String organizationName) {
        var response = authService.register(new RegisterRequest(email, PASSWORD, organizationName));
        return new Account(response.userId(), email, response.tenants().get(0).tenantId());
    }

    private static String bearer(String token) { return "Bearer " + token; }

    private record Account(Long userId, String email, Long tenantId) {}
}

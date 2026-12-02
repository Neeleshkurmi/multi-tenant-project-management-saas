package com.example.pms.task.integration;

import com.example.pms.auth.dto.*;
import com.example.pms.auth.service.AuthService;
import com.example.pms.project.dto.CreateProjectRequest;
import com.example.pms.tenant.entity.TenantMembership;
import com.example.pms.tenant.entity.TenantRole;
import com.example.pms.tenant.repository.TenantMembershipRepository;
import com.example.pms.user.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TaskControllerIntegrationTest {
    @Autowired MockMvc mockMvc;
    @Autowired AuthService authService;
    @Autowired ObjectMapper objectMapper;
    @Autowired TenantMembershipRepository membershipRepository;
    @Autowired AppUserRepository userRepository;

    private record TenantSession(String token, Long tenantId, Long userId) { }

    private TenantSession createTenant(String email, String org) throws Exception {
        String password = "StrongPassword123";
        authService.register(new RegisterRequest(email, password, org));
        AuthResponse login = authService.login(new LoginRequest(email, password));
        Long tenantId = login.tenants().get(0).tenantId();
        String response = mockMvc.perform(post("/api/auth/select-tenant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + login.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SelectTenantRequest(tenantId))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new TenantSession(objectMapper.readValue(response, TenantSelectionResponse.class).accessToken(), tenantId,
                userRepository.findByEmail(email).orElseThrow().getId());
    }

    private Long createProject(String token, String name) throws Exception {
        String response = mockMvc.perform(post("/api/projects")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateProjectRequest(name))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }

    @Test
    void taskLifecycleFiltersAndRejectsInvalidTransitions() throws Exception {
        TenantSession owner = createTenant("task-owner@example.com", "Task Org");
        Long projectId = createProject(owner.token(), "Task Project");
        String created = mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Prepare release\",\"description\":\"Review build\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("TODO"))
                .andReturn().getResponse().getContentAsString();
        long taskId = objectMapper.readTree(created).get("id").asLong();

        mockMvc.perform(patch("/api/tasks/{id}/status", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DONE\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(patch("/api/tasks/{id}/status", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mockMvc.perform(patch("/api/tasks/{id}/status", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DONE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DONE"));
        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .param("status", "DONE").param("search", "release")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(taskId))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(post("/api/tasks/{id}/comments", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Release checklist reviewed\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.authorEmail").value("task-owner@example.com"));
        mockMvc.perform(get("/api/tasks/{id}/comments", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].body").value("Release checklist reviewed"));
        mockMvc.perform(get("/api/projects/{id}/activity", projectId)
                        .param("taskId", Long.toString(taskId))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(4))
                .andExpect(jsonPath("$.content[0].type").value("COMMENT_ADDED"));
        mockMvc.perform(delete("/api/tasks/{id}", taskId).header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/projects/{id}/tasks/{taskId}", projectId, taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void listingUsesStableBoundedPagesWithinTheAuthorizedProject() throws Exception {
        TenantSession owner = createTenant("task-pagination@example.com", "Pagination Org");
        Long projectId = createProject(owner.token(), "Pagination Project");
        long[] ids = new long[3];
        for (int index = 0; index < ids.length; index++) {
            String created = mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Task %d\"}".formatted(index)))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            ids[index] = objectMapper.readTree(created).get("id").asLong();
        }

        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .param("page", "0").param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(ids[2]))
                .andExpect(jsonPath("$.content[1].id").value(ids[1]))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));

        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .param("page", "1").param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(ids[0]))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true));

        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .param("size", "101")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .param("page", "-1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validatesTaskInputAndTenantBoundaries() throws Exception {
        TenantSession tenantA = createTenant("task-a@example.com", "Org A");
        TenantSession tenantB = createTenant("task-b@example.com", "Org B");
        Long projectA = createProject(tenantA.token(), "Private Project");

        mockMvc.perform(post("/api/projects/{id}/tasks", projectA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/projects/{id}/tasks", projectA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tenantB.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Cross tenant\"}"))
                .andExpect(status().isNotFound());
        String created = mockMvc.perform(post("/api/projects/{id}/tasks", projectA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tenantA.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Private task\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long taskId = objectMapper.readTree(created).get("id").asLong();
        mockMvc.perform(get("/api/projects/{id}/tasks/{taskId}", projectA, taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tenantB.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/projects/{id}/tasks", projectA)
                        .param("page", "0").param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tenantB.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void assigneeMustBelongToTaskTenantAndMembersCannotEditTasks() throws Exception {
        TenantSession owner = createTenant("task-owner-role@example.com", "Role Org");
        TenantSession outsider = createTenant("task-outsider@example.com", "Outside Org");
        Long projectId = createProject(owner.token(), "Role Project");
        String privateTask = mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Private to project members\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long privateTaskId = objectMapper.readTree(privateTask).get("id").asLong();

        mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Bad assignee\",\"assigneeId\":%d}".formatted(outsider.userId())))
                .andExpect(status().isForbidden());

        TenantSession member = createTenant("task-member@example.com", "Member Org");
        TenantMembership ownerMembership = membershipRepository.findByUser_IdAndTenant_Id(owner.userId(), owner.tenantId()).orElseThrow();
        membershipRepository.save(new TenantMembership(
                userRepository.findById(member.userId()).orElseThrow(), ownerMembership.getTenant(), TenantRole.MEMBER));

        AuthResponse memberLogin = authService.login(new LoginRequest("task-member@example.com", "StrongPassword123"));
        String selectedMember = mockMvc.perform(post("/api/auth/select-tenant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberLogin.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SelectTenantRequest(owner.tenantId()))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String memberToken = objectMapper.readValue(selectedMember, TenantSelectionResponse.class).accessToken();

        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/tasks/{id}", privateTaskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Probe\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Task not found"));
        mockMvc.perform(put("/api/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":%d,\"role\":\"MEMBER\"}".formatted(member.userId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("MEMBER"));
        mockMvc.perform(get("/api/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(put("/api/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":%d,\"role\":\"MEMBER\"}".formatted(owner.userId())))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));

        String assignedTask = mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Assigned task\",\"assigneeId\":%d}".formatted(member.userId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assigneeId").value(member.userId()))
                .andReturn().getResponse().getContentAsString();
        long taskId = objectMapper.readTree(assignedTask).get("id").asLong();

        mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Member task\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/tasks/{id}", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Member edit\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/tasks/{id}/status", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        TenantSession viewer = createTenant("task-viewer@example.com", "Viewer Org");
        membershipRepository.save(new TenantMembership(
                userRepository.findById(viewer.userId()).orElseThrow(), ownerMembership.getTenant(), TenantRole.MEMBER));
        AuthResponse viewerLogin = authService.login(new LoginRequest("task-viewer@example.com", "StrongPassword123"));
        String selectedViewer = mockMvc.perform(post("/api/auth/select-tenant")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerLogin.accessToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new SelectTenantRequest(owner.tenantId()))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String viewerToken = objectMapper.readValue(selectedViewer, TenantSelectionResponse.class).accessToken();
        mockMvc.perform(put("/api/projects/{id}/members", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + owner.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":%d,\"role\":\"VIEWER\"}".formatted(viewer.userId())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"Viewer write\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/tasks/{id}/comments", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Viewer write\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/tasks/{id}/status", taskId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DONE\"}"))
                .andExpect(status().isForbidden());
    }
}

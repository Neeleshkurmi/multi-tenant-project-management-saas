package com.example.pms.project.controller;

import com.example.pms.project.dto.CreateProjectRequest;
import com.example.pms.project.dto.ProjectResponse;
import com.example.pms.project.dto.UpdateProjectRequest;
import com.example.pms.project.entity.Project;
import com.example.pms.project.entity.ProjectStatus;
import com.example.pms.project.services.ProjectService;
import com.example.pms.utils.TenantUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;
    private final TenantUtil tenantUtil;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectResponse createProject(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateProjectRequest request
    ) {
        Project project = projectService.createProject(
                tenantUtil.extractUserId(jwt),
                request.name()
        );

        return toResponse(project);
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archiveProject(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long projectId
    ) {
        projectService.archiveProject(
                tenantUtil.extractUserId(jwt),
                projectId
        );
    }

    @PutMapping("/{projectId}")
    public ProjectResponse updateProject(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long projectId,
            @Valid @RequestBody UpdateProjectRequest request
    ) {
        Project project = projectService.updateProject(
                tenantUtil.extractUserId(jwt),
                projectId,
                request.name()
        );

        return toResponse(project);
    }

    @GetMapping
    public List<ProjectResponse> getProjects(
            @AuthenticationPrincipal Jwt jwt
    ) {
        return projectService.getProjects(tenantUtil.extractUserId(jwt))
                .stream()
                .map(ProjectController::toResponse)
                .toList();
    }

    @GetMapping("/{projectId}")
    public ProjectResponse getProject(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long projectId
    ) {
        Project project = projectService.getProject(
                tenantUtil.extractUserId(jwt),
                projectId
        );

        return toResponse(project);
    }


    private static ProjectResponse toResponse(Project project) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getStatus()
        );
    }
}
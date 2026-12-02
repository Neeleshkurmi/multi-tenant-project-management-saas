package com.example.pms.project.services;

import com.example.pms.activity.entity.ActivityType;
import com.example.pms.activity.service.ActivityHistoryService;
import com.example.pms.project.entity.Project;
import com.example.pms.project.entity.ProjectStatus;
import com.example.pms.project.entity.ProjectMemberRole;
import com.example.pms.project.entity.ProjectMembership;
import com.example.pms.project.exception.ProjectAlreadyExistsException;
import com.example.pms.project.exception.ProjectNotFoundException;
import com.example.pms.project.repository.ProjectRepository;
import com.example.pms.project.repository.ProjectMembershipRepository;
import com.example.pms.tenant.TenantFilterActivator;
import com.example.pms.tenant.context.TenantContext;
import com.example.pms.tenant.entity.TenantRole;
import com.example.pms.tenant.services.TenantAuthorizationService;
import com.example.pms.utils.TenantUtil;
import com.example.pms.user.repository.AppUserRepository;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository projectMembershipRepository;
    private final AppUserRepository appUserRepository;
    private final ProjectAccessService projectAccessService;
    private final ActivityHistoryService activityHistoryService;
    private final TenantFilterActivator tenantFilterActivator;
    private final TenantAuthorizationService authorizationService;
    private final EntityManager entityManager;
    private final TenantUtil tenantUtil;

    @Transactional
    public Project createProject(Long userId, String name) {
        String tenantId = tenantUtil.getSelectedTenantId();

        authorizationService.requireRole(
                userId,
                Long.valueOf(tenantId),
                TenantRole.OWNER,
                TenantRole.ADMIN
        );

        tenantFilterActivator.activate(entityManager);

        String normalizedName = validateName(name);

        if (projectRepository.existsByTenantIdAndNameIgnoreCase(
                tenantId,
                normalizedName
        )) {
            throw new ProjectAlreadyExistsException();
        }

        Project project = new Project(tenantId, normalizedName);

        try {
            Project saved = projectRepository.save(project);
            var creator = appUserRepository.findById(userId)
                    .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
            projectMembershipRepository.save(new ProjectMembership(tenantId, saved, creator, ProjectMemberRole.ADMIN));
            activityHistoryService.record(tenantId, saved.getId(), null, userId,
                    ActivityType.PROJECT_CREATED, "Created project " + saved.getName());
            return saved;
        } catch (DataIntegrityViolationException exception) {
            // The pre-check gives a friendly fast path; the database constraint
            // remains authoritative when two creates race past that check.
            throw new ProjectAlreadyExistsException();
        }
    }

    @Transactional(readOnly = true)
    public List<Project> getProjects(Long userId) {
        String tenantId = tenantUtil.getSelectedTenantId();
        var tenantMembership = authorizationService.requireMembership(userId, Long.valueOf(tenantId));
        tenantFilterActivator.activate(entityManager);
        if (tenantMembership.getRole() == TenantRole.OWNER || tenantMembership.getRole() == TenantRole.ADMIN) {
            return projectRepository.findAllByStatus(ProjectStatus.ACTIVE);
        }
        return projectMembershipRepository.findAllByTenantIdAndUser_IdAndProject_Status(
                        tenantId, userId, ProjectStatus.ACTIVE)
                .stream().map(ProjectMembership::getProject).toList();
    }

    @Transactional(readOnly = true)
    public Project getProject(Long userId, Long projectId) {
        Objects.requireNonNull(projectId, "projectId must not be null");

        return projectAccessService.requireActiveProject(userId, tenantUtil.getSelectedTenantId(), projectId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER, ProjectMemberRole.VIEWER);
    }

    @Transactional
    public Project updateProject(
            Long userId,
            Long projectId,
            String name
    ) {
        Objects.requireNonNull(projectId, "projectId must not be null");

        String tenantId = tenantUtil.getSelectedTenantId();

        Project project = projectAccessService.requireActiveProject(userId, tenantId, projectId, ProjectMemberRole.ADMIN);

        String normalizedName = validateName(name);

        if (!project.getName().equalsIgnoreCase(normalizedName)
                && projectRepository.existsByTenantIdAndNameIgnoreCase(
                tenantId,
                normalizedName
        )) {
            throw new ProjectAlreadyExistsException();
        }

        String previousName = project.getName();
        project.rename(normalizedName);
        if (!previousName.equals(project.getName())) {
            activityHistoryService.record(tenantId, projectId, null, userId,
                    ActivityType.PROJECT_UPDATED, "Renamed project from " + previousName + " to " + project.getName());
        }

        return project;
    }

    @Transactional
    public void archiveProject(Long userId, Long projectId) {
        Objects.requireNonNull(projectId, "projectId must not be null");

        Project project = projectAccessService.requireActiveProject(userId, tenantUtil.getSelectedTenantId(), projectId,
                ProjectMemberRole.ADMIN);

        project.archive();
        activityHistoryService.record(tenantUtil.getSelectedTenantId(), projectId, null, userId,
                ActivityType.PROJECT_ARCHIVED, "Archived project " + project.getName());
    }


    private String validateName(String name) {
        Objects.requireNonNull(name, "Project name must not be null");

        String normalized = name.trim();

        if (normalized.isEmpty() || normalized.length() > 150) {
            throw new IllegalArgumentException(
                    "Project name must contain between 1 and 150 characters"
            );
        }

        return normalized;
    }
}

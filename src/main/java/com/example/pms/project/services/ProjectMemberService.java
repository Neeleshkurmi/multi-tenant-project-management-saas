package com.example.pms.project.services;

import com.example.pms.activity.entity.ActivityType;
import com.example.pms.activity.service.ActivityHistoryService;
import com.example.pms.project.entity.Project;
import com.example.pms.project.entity.ProjectMemberRole;
import com.example.pms.project.entity.ProjectMembership;
import com.example.pms.project.repository.ProjectMembershipRepository;
import com.example.pms.tenant.repository.TenantMembershipRepository;
import com.example.pms.user.entity.AppUser;
import com.example.pms.user.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProjectMemberService {
    private static final int MAX_PAGE_SIZE = 100;
    private final ProjectMembershipRepository projectMembershipRepository;
    private final TenantMembershipRepository tenantMembershipRepository;
    private final AppUserRepository appUserRepository;
    private final ProjectAccessService projectAccessService;
    private final ActivityHistoryService activityHistoryService;

    @Transactional(readOnly = true)
    public Page<ProjectMembership> list(Long userId, String tenantId, Long projectId, int page, int size) {
        validatePage(page, size);
        projectAccessService.requireActiveProject(userId, tenantId, projectId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER, ProjectMemberRole.VIEWER);
        return projectMembershipRepository.findAllByTenantIdAndProject_Id(tenantId, projectId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id")));
    }

    @Transactional
    public ProjectMembership add(Long actorId, String tenantId, Long projectId, Long userId, ProjectMemberRole role) {
        Project project = projectAccessService.requireActiveProject(actorId, tenantId, projectId, ProjectMemberRole.ADMIN);
        if (tenantMembershipRepository.findByUser_IdAndTenant_Id(userId, Long.valueOf(tenantId)).isEmpty()) {
            throw new AccessDeniedException("Project members must belong to the selected organisation");
        }
        if (role == null) throw new IllegalArgumentException("Project role is required");
        ProjectMembership existing = projectMembershipRepository
                .findByTenantIdAndProject_IdAndUser_Id(tenantId, projectId, userId).orElse(null);
        if (existing != null) {
            ProjectMemberRole previousRole = existing.getRole();
            if (previousRole == ProjectMemberRole.ADMIN && role != ProjectMemberRole.ADMIN
                    && projectMembershipRepository.countByTenantIdAndProject_IdAndRole(
                    tenantId, projectId, ProjectMemberRole.ADMIN) <= 1) {
                throw new IllegalStateException("A project must retain at least one project administrator");
            }
            existing.changeRole(role);
            if (previousRole != role) activityHistoryService.record(tenantId, projectId, null, actorId,
                    ActivityType.PROJECT_MEMBER_ROLE_CHANGED, "Changed project role for user " + userId);
            return existing;
        }
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new AccessDeniedException("Project members must belong to the selected organisation"));
        ProjectMembership saved = projectMembershipRepository.save(new ProjectMembership(tenantId, project, user, role));
        activityHistoryService.record(tenantId, projectId, null, actorId,
                ActivityType.PROJECT_MEMBER_ADDED, "Added user " + userId + " to the project");
        return saved;
    }

    @Transactional
    public void remove(Long actorId, String tenantId, Long projectId, Long targetUserId) {
        projectAccessService.requireActiveProject(actorId, tenantId, projectId, ProjectMemberRole.ADMIN);
        ProjectMembership target = projectMembershipRepository.findByTenantIdAndProject_IdAndUser_Id(
                tenantId, projectId, targetUserId).orElseThrow(() -> new IllegalArgumentException("Project member not found"));
        if (target.getRole() == ProjectMemberRole.ADMIN
                && projectMembershipRepository.countByTenantIdAndProject_IdAndRole(tenantId, projectId, ProjectMemberRole.ADMIN) <= 1) {
            throw new IllegalStateException("A project must retain at least one project administrator");
        }
        Long removedUserId = target.getUser().getId();
        projectMembershipRepository.delete(target);
        activityHistoryService.record(tenantId, projectId, null, actorId,
                ActivityType.PROJECT_MEMBER_REMOVED, "Removed user " + removedUserId + " from the project");
    }

    private static void validatePage(int page, int size) {
        if (page < 0) throw new IllegalArgumentException("Page must be zero or greater");
        if (size < 1 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
    }
}

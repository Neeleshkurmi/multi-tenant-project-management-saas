package com.example.pms.project.services;

import com.example.pms.project.entity.Project;
import com.example.pms.project.entity.ProjectMemberRole;
import com.example.pms.project.entity.ProjectMembership;
import com.example.pms.project.entity.ProjectStatus;
import com.example.pms.project.exception.ProjectNotFoundException;
import com.example.pms.project.repository.ProjectMembershipRepository;
import com.example.pms.project.repository.ProjectRepository;
import com.example.pms.tenant.TenantFilterActivator;
import com.example.pms.tenant.context.TenantContext;
import com.example.pms.tenant.entity.TenantMembership;
import com.example.pms.tenant.entity.TenantRole;
import com.example.pms.tenant.services.TenantAuthorizationService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
@RequiredArgsConstructor
public class ProjectAccessService {
    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository membershipRepository;
    private final TenantAuthorizationService tenantAuthorizationService;
    private final TenantFilterActivator tenantFilterActivator;
    private final EntityManager entityManager;

    public Project requireActiveProject(Long userId, String tenantId, Long projectId,
                                         ProjectMemberRole... allowedRoles) {
        activateTenant(tenantId);
        TenantMembership tenantMembership = tenantAuthorizationService
                .requireMembership(userId, Long.valueOf(tenantId));
        Project project = projectRepository.findById(projectId)
                .filter(p -> p.getStatus() == ProjectStatus.ACTIVE && tenantId.equals(p.getTenantId()))
                .orElseThrow(() -> new ProjectNotFoundException(projectId));

        if (tenantMembership.getRole() == TenantRole.OWNER || tenantMembership.getRole() == TenantRole.ADMIN) {
            return project;
        }

        ProjectMembership projectMembership = membershipRepository
                .findByTenantIdAndProject_IdAndUser_Id(tenantId, projectId, userId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
        if (allowedRoles.length > 0 && !Arrays.asList(allowedRoles).contains(projectMembership.getRole())) {
            throw new AccessDeniedException("You do not have permission to perform this project action");
        }
        return project;
    }

    public ProjectMembership requireProjectMembership(Long userId, String tenantId, Long projectId) {
        activateTenant(tenantId);
        tenantAuthorizationService.requireMembership(userId, Long.valueOf(tenantId));
        return membershipRepository.findByTenantIdAndProject_IdAndUser_Id(tenantId, projectId, userId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
    }

    public void activateTenant(String tenantId) {
        if (!TenantContext.getTenantId().equals(tenantId)) {
            throw new AccessDeniedException("Selected tenant does not match the authenticated tenant");
        }
        tenantFilterActivator.activate(entityManager);
    }
}

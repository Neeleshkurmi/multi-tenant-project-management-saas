package com.example.pms.project.repository;

import com.example.pms.project.entity.ProjectMemberRole;
import com.example.pms.project.entity.ProjectMembership;
import com.example.pms.project.entity.ProjectStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectMembershipRepository extends JpaRepository<ProjectMembership, Long> {
    Optional<ProjectMembership> findByTenantIdAndProject_IdAndUser_Id(String tenantId, Long projectId, Long userId);
    Optional<ProjectMembership> findByIdAndTenantIdAndProject_Id(Long id, String tenantId, Long projectId);
    boolean existsByTenantIdAndProject_IdAndUser_Id(String tenantId, Long projectId, Long userId);
    Page<ProjectMembership> findAllByTenantIdAndProject_Id(String tenantId, Long projectId, Pageable pageable);
    List<ProjectMembership> findAllByTenantIdAndUser_IdAndProject_Status(String tenantId, Long userId, ProjectStatus status);
    long countByTenantIdAndProject_IdAndRole(String tenantId, Long projectId, ProjectMemberRole role);
}

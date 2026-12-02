package com.example.pms.project.entity;

import com.example.pms.tenant.model.TenantScopedEntity;
import com.example.pms.user.entity.AppUser;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Filter;

import java.util.Objects;

@Getter
@Entity
@Table(name = "project_memberships",
        uniqueConstraints = @UniqueConstraint(name = "uk_project_member", columnNames = {"project_id", "user_id"}),
        indexes = @Index(name = "idx_project_membership_tenant_user", columnList = "tenant_id, user_id"))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
public class ProjectMembership extends TenantScopedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProjectMemberRole role;

    protected ProjectMembership() { }

    public ProjectMembership(String tenantId, Project project, AppUser user, ProjectMemberRole role) {
        super(tenantId);
        this.project = Objects.requireNonNull(project, "project must not be null");
        this.user = Objects.requireNonNull(user, "user must not be null");
        this.role = Objects.requireNonNull(role, "role must not be null");
        if (!tenantId.equals(project.getTenantId())) {
            throw new IllegalArgumentException("Project must belong to the membership tenant");
        }
    }

    public void changeRole(ProjectMemberRole role) {
        this.role = Objects.requireNonNull(role, "role must not be null");
    }
}

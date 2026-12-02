package com.example.pms.activity.entity;

import com.example.pms.project.entity.Project;
import com.example.pms.task.entity.Task;
import com.example.pms.tenant.model.TenantScopedEntity;
import com.example.pms.user.entity.AppUser;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.util.Objects;

@Getter
@Entity
@Table(name = "activity_events", indexes = @Index(name = "idx_activity_tenant_project_created", columnList = "tenant_id, project_id, created_at"))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
public class ActivityEvent extends TenantScopedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "task_id", updatable = false)
    private Task task;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false, updatable = false)
    private AppUser actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private ActivityType type;

    @Column(nullable = false, length = 500, updatable = false)
    private String summary;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected ActivityEvent() { }

    public ActivityEvent(String tenantId, Project project, Task task, AppUser actor, ActivityType type, String summary) {
        super(tenantId);
        this.project = Objects.requireNonNull(project, "project must not be null");
        this.actor = Objects.requireNonNull(actor, "actor must not be null");
        this.type = Objects.requireNonNull(type, "type must not be null");
        this.summary = Objects.requireNonNull(summary, "summary must not be null").trim();
        if (this.summary.isEmpty() || this.summary.length() > 500 || !tenantId.equals(project.getTenantId())
                || (task != null && !tenantId.equals(task.getTenantId()))) {
            throw new IllegalArgumentException("Activity event is invalid for this tenant");
        }
        this.task = task;
        this.createdAt = Instant.now();
    }
}

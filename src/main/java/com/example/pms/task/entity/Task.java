package com.example.pms.task.entity;

import com.example.pms.project.entity.Project;
import com.example.pms.tenant.model.TenantScopedEntity;
import com.example.pms.user.entity.AppUser;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Filter;

import java.util.Objects;

@Getter
@Entity
@Table(name = "tasks", indexes = {
        @Index(name = "idx_tasks_tenant_project_status", columnList = "tenant_id, project_id, status"),
        @Index(name = "idx_tasks_assignee", columnList = "tenant_id, assignee_id")
})
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
public class Task extends TenantScopedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 4000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TaskStatus status;

    @Version
    @Column(nullable = false)
    private long version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private AppUser assignee;

    protected Task() { }

    public Task(String tenantId, Project project, String title, String description, AppUser assignee) {
        super(tenantId);
        this.project = Objects.requireNonNull(project, "project must not be null");
        if (!tenantId.equals(project.getTenantId())) {
            throw new IllegalArgumentException("Project must belong to the task tenant");
        }
        this.title = normalizeTitle(title);
        this.description = normalizeDescription(description);
        this.assignee = assignee;
        this.status = TaskStatus.TODO;
    }

    public void update(String title, String description, AppUser assignee) {
        if (status == TaskStatus.ARCHIVED) {
            throw new IllegalStateException("Archived tasks cannot be edited");
        }
        this.title = normalizeTitle(title);
        this.description = normalizeDescription(description);
        this.assignee = assignee;
    }

    public void transitionTo(TaskStatus next) {
        Objects.requireNonNull(next, "status must not be null");
        boolean allowed = switch (status) {
            case TODO -> next == TaskStatus.IN_PROGRESS || next == TaskStatus.ARCHIVED;
            case IN_PROGRESS -> next == TaskStatus.TODO || next == TaskStatus.DONE || next == TaskStatus.ARCHIVED;
            case DONE -> next == TaskStatus.TODO || next == TaskStatus.ARCHIVED;
            case ARCHIVED -> false;
        };
        if (!allowed) {
            throw new IllegalStateException("Task cannot transition from " + status + " to " + next);
        }
        this.status = next;
    }

    private static String normalizeTitle(String title) {
        Objects.requireNonNull(title, "Task title must not be null");
        String normalized = title.trim();
        if (normalized.isEmpty() || normalized.length() > 150) {
            throw new IllegalArgumentException("Task title must contain between 1 and 150 characters");
        }
        return normalized;
    }

    private static String normalizeDescription(String description) {
        if (description == null) return null;
        String normalized = description.trim();
        if (normalized.length() > 4000) {
            throw new IllegalArgumentException("Task description must not exceed 4000 characters");
        }
        return normalized.isEmpty() ? null : normalized;
    }
}

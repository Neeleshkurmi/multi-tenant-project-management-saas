package com.example.pms.task.entity;

import com.example.pms.tenant.model.TenantScopedEntity;
import com.example.pms.user.entity.AppUser;
import jakarta.persistence.*;
import lombok.Getter;
import org.hibernate.annotations.Filter;

import java.time.Instant;
import java.util.Objects;

@Getter
@Entity
@Table(name = "task_comments", indexes = @Index(name = "idx_task_comments_tenant_task_created", columnList = "tenant_id, task_id, created_at"))
@Filter(name = "tenantFilter", condition = "tenant_id = :tenantId")
public class TaskComment extends TenantScopedEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "task_id", nullable = false, updatable = false)
    private Task task;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "author_id", nullable = false, updatable = false)
    private AppUser author;

    @Column(nullable = false, length = 4000, updatable = false)
    private String body;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected TaskComment() { }

    public TaskComment(String tenantId, Task task, AppUser author, String body) {
        super(tenantId);
        this.task = Objects.requireNonNull(task, "task must not be null");
        this.author = Objects.requireNonNull(author, "author must not be null");
        if (!tenantId.equals(task.getTenantId())) throw new IllegalArgumentException("Task must belong to comment tenant");
        String normalized = Objects.requireNonNull(body, "Comment body is required").trim();
        if (normalized.isEmpty() || normalized.length() > 4000) {
            throw new IllegalArgumentException("Comment must contain between 1 and 4000 characters");
        }
        this.body = normalized;
        this.createdAt = Instant.now();
    }
}

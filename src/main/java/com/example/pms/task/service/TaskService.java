package com.example.pms.task.service;

import com.example.pms.activity.entity.ActivityType;
import com.example.pms.activity.service.ActivityHistoryService;
import com.example.pms.project.entity.Project;
import com.example.pms.project.entity.ProjectMemberRole;
import com.example.pms.project.exception.ProjectNotFoundException;
import com.example.pms.project.services.ProjectAccessService;
import com.example.pms.task.entity.Task;
import com.example.pms.task.entity.TaskStatus;
import com.example.pms.task.exception.TaskNotFoundException;
import com.example.pms.task.exception.TaskVersionConflictException;
import com.example.pms.task.repository.TaskRepository;
import com.example.pms.tenant.repository.TenantMembershipRepository;
import com.example.pms.user.entity.AppUser;
import com.example.pms.user.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.dao.ConcurrencyFailureException;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TaskService {
    private static final int MAX_PAGE_SIZE = 100;

    private final TaskRepository taskRepository;
    private final ProjectAccessService projectAccessService;
    private final ActivityHistoryService activityHistoryService;
    private final TenantMembershipRepository membershipRepository;
    private final AppUserRepository userRepository;
    private final MeterRegistry meterRegistry;

    @Transactional
    public Task create(Long userId, String tenantId, Long projectId, String title, String description, Long assigneeId) {
        Project project = projectAccessService.requireActiveProject(userId, tenantId, projectId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER);
        AppUser assignee = resolveAssignee(tenantId, projectId, assigneeId);
        Task task = taskRepository.save(new Task(tenantId, project, title, description, assignee));
        activityHistoryService.record(tenantId, projectId, task, userId, ActivityType.TASK_CREATED,
                "Created task " + task.getTitle());
        if (assignee != null) activityHistoryService.record(tenantId, projectId, task, userId,
                ActivityType.TASK_ASSIGNED, "Assigned task " + task.getId());
        return task;
    }

    @Transactional(readOnly = true)
    public Page<Task> list(Long userId, String tenantId, Long projectId, TaskStatus status,
                           Long assigneeId, String search, int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be zero or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        projectAccessService.requireActiveProject(userId, tenantId, projectId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER, ProjectMemberRole.VIEWER);
        if (assigneeId != null) resolveAssignee(tenantId, projectId, assigneeId);
        if (status != null && status == TaskStatus.ARCHIVED) throw new IllegalArgumentException("Archived tasks are not included in active task lists");
        String normalizedSearch = search == null || search.isBlank() ? null : search.trim();
        if (normalizedSearch != null && normalizedSearch.length() > 100) {
            throw new IllegalArgumentException("Search text must not exceed 100 characters");
        }
        PageRequest pageable = PageRequest.of(page, size, org.springframework.data.domain.Sort.by(
                org.springframework.data.domain.Sort.Direction.DESC, "id"));
        return taskRepository.searchProjectTasks(tenantId, projectId, TaskStatus.ARCHIVED,
                status, assigneeId, normalizedSearch, pageable);
    }

    @Transactional(readOnly = true)
    public Task get(Long userId, String tenantId, Long projectId, Long taskId) {
        requireTaskProjectAccess(userId, tenantId, projectId, taskId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER, ProjectMemberRole.VIEWER);
        Task task = taskRepository.findByIdAndTenantIdAndProject_Id(taskId, tenantId, projectId)
                .orElseThrow(() -> new TaskNotFoundException(taskId));
        if (task.getStatus() == TaskStatus.ARCHIVED) throw new TaskNotFoundException(taskId);
        return task;
    }

    @Transactional
    public Task update(Long userId, String tenantId, Long taskId, String title, String description,
                       Long assigneeId, Long expectedVersion) {
        Task task = taskRepository.findByIdAndTenantId(taskId, tenantId).orElseThrow(() -> new TaskNotFoundException(taskId));
        Long projectId = task.getProject().getId();
        requireTaskProjectAccess(userId, tenantId, projectId, taskId, ProjectMemberRole.ADMIN);
        Timer.Sample timerSample = Timer.start(meterRegistry);
        meterRegistry.counter("pms.tasks.update.attempts").increment();
        try {
            if (expectedVersion != null && expectedVersion.longValue() != task.getVersion()) {
                meterRegistry.counter("pms.tasks.update.conflicts").increment();
                throw new TaskVersionConflictException();
            }
            String previousTitle = task.getTitle();
            String previousDescription = task.getDescription();
            Long previousAssigneeId = task.getAssignee() == null ? null : task.getAssignee().getId();
            AppUser newAssignee = resolveAssignee(tenantId, projectId, assigneeId);
            task.update(title, description, newAssignee);
            if (!previousTitle.equals(task.getTitle()) || !java.util.Objects.equals(previousDescription, task.getDescription())) {
                activityHistoryService.record(tenantId, projectId, task, userId, ActivityType.TASK_UPDATED,
                        "Updated task " + task.getId());
            }
            Long newAssigneeId = newAssignee == null ? null : newAssignee.getId();
            if (!java.util.Objects.equals(previousAssigneeId, newAssigneeId)) {
                activityHistoryService.record(tenantId, projectId, task, userId, ActivityType.TASK_ASSIGNED,
                        newAssignee == null ? "Unassigned task " + task.getId() : "Assigned task " + task.getId() + " to user " + newAssigneeId);
            }
            return taskRepository.saveAndFlush(task);
        } catch (ConcurrencyFailureException exception) {
            meterRegistry.counter("pms.tasks.update.conflicts").increment();
            throw exception;
        } finally {
            timerSample.stop(Timer.builder("pms.tasks.update.duration")
                    .publishPercentileHistogram()
                    .register(meterRegistry));
        }
    }

    @Transactional
    public Task transition(Long userId, String tenantId, Long taskId, TaskStatus status) {
        Task task = taskRepository.findByIdAndTenantId(taskId, tenantId).orElseThrow(() -> new TaskNotFoundException(taskId));
        requireTaskProjectAccess(userId, tenantId, task.getProject().getId(), taskId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER);
        TaskStatus previousStatus = task.getStatus();
        task.transitionTo(status);
        activityHistoryService.record(tenantId, task.getProject().getId(), task, userId,
                ActivityType.TASK_STATUS_CHANGED, "Changed task " + task.getId() + " from " + previousStatus + " to " + status);
        return task;
    }

    @Transactional
    public void archive(Long userId, String tenantId, Long taskId) {
        Task task = taskRepository.findByIdAndTenantId(taskId, tenantId).orElseThrow(() -> new TaskNotFoundException(taskId));
        Long projectId = task.getProject().getId();
        requireTaskProjectAccess(userId, tenantId, projectId, taskId, ProjectMemberRole.ADMIN);
        task.transitionTo(TaskStatus.ARCHIVED);
        activityHistoryService.record(tenantId, projectId, task, userId, ActivityType.TASK_ARCHIVED,
                "Archived task " + task.getId());
    }

    private AppUser resolveAssignee(String tenantId, Long projectId, Long assigneeId) {
        if (assigneeId == null) return null;
        boolean member = membershipRepository.findByUser_IdAndTenant_Id(assigneeId, Long.valueOf(tenantId)).isPresent();
        if (!member) throw new org.springframework.security.access.AccessDeniedException("Assignee must be a member of this organisation");
        projectAccessService.requireActiveProject(assigneeId, tenantId, projectId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER, ProjectMemberRole.VIEWER);
        return userRepository.findById(assigneeId).orElseThrow(() ->
                new org.springframework.security.access.AccessDeniedException("Assignee must be a member of this organisation"));
    }

    private void requireTaskProjectAccess(Long userId, String tenantId, Long projectId,
                                          Long taskId, ProjectMemberRole... allowedRoles) {
        try {
            projectAccessService.requireActiveProject(userId, tenantId, projectId, allowedRoles);
        } catch (ProjectNotFoundException exception) {
            throw new TaskNotFoundException(taskId);
        }
    }
}

package com.example.pms.task.service;

import com.example.pms.activity.entity.ActivityType;
import com.example.pms.activity.service.ActivityHistoryService;
import com.example.pms.project.entity.ProjectMemberRole;
import com.example.pms.project.exception.ProjectNotFoundException;
import com.example.pms.project.services.ProjectAccessService;
import com.example.pms.task.entity.Task;
import com.example.pms.task.entity.TaskComment;
import com.example.pms.task.entity.TaskStatus;
import com.example.pms.task.exception.TaskNotFoundException;
import com.example.pms.task.repository.TaskCommentRepository;
import com.example.pms.task.repository.TaskRepository;
import com.example.pms.user.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TaskCommentService {
    private static final int MAX_PAGE_SIZE = 100;
    private final TaskCommentRepository commentRepository;
    private final TaskRepository taskRepository;
    private final AppUserRepository userRepository;
    private final ProjectAccessService projectAccessService;
    private final ActivityHistoryService activityHistoryService;

    @Transactional
    public TaskComment add(Long actorId, String tenantId, Long taskId, String body) {
        projectAccessService.activateTenant(tenantId);
        Task task = taskRepository.findByIdAndTenantId(taskId, tenantId)
                .orElseThrow(() -> new TaskNotFoundException(taskId));
        requireTaskProjectAccess(actorId, tenantId, task.getProject().getId(), taskId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER);
        if (task.getStatus() == TaskStatus.ARCHIVED) throw new TaskNotFoundException(taskId);
        var author = userRepository.findById(actorId).orElseThrow(() -> new IllegalArgumentException("Comment author not found"));
        TaskComment comment = commentRepository.save(new TaskComment(tenantId, task, author, body));
        activityHistoryService.record(tenantId, task.getProject().getId(), task, actorId,
                ActivityType.COMMENT_ADDED, "Added a comment to task " + task.getId());
        return comment;
    }

    @Transactional(readOnly = true)
    public Page<TaskComment> list(Long userId, String tenantId, Long taskId, int page, int size) {
        validatePage(page, size);
        projectAccessService.activateTenant(tenantId);
        Task task = taskRepository.findByIdAndTenantId(taskId, tenantId)
                .orElseThrow(() -> new TaskNotFoundException(taskId));
        requireTaskProjectAccess(userId, tenantId, task.getProject().getId(), taskId,
                ProjectMemberRole.ADMIN, ProjectMemberRole.MEMBER, ProjectMemberRole.VIEWER);
        if (task.getStatus() == TaskStatus.ARCHIVED) throw new TaskNotFoundException(taskId);
        return commentRepository.findAllByTenantIdAndTask_Id(tenantId, taskId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id")));
    }

    private static void validatePage(int page, int size) {
        if (page < 0) throw new IllegalArgumentException("Page must be zero or greater");
        if (size < 1 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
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

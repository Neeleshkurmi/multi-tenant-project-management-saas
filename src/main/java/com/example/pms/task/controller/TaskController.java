package com.example.pms.task.controller;

import com.example.pms.task.dto.*;
import com.example.pms.task.entity.TaskStatus;
import com.example.pms.task.service.TaskService;
import com.example.pms.utils.TenantUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class TaskController {
    private static final int MAX_PAGE_SIZE = 100;

    private final TaskService taskService;
    private final TenantUtil tenantUtil;

    @PostMapping("/api/projects/{projectId}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskResponse create(@AuthenticationPrincipal Jwt jwt, @PathVariable Long projectId, @Valid @RequestBody CreateTaskRequest request) {
        return TaskResponse.from(taskService.create(tenantUtil.extractUserId(jwt), tenantUtil.getSelectedTenantId(), projectId, request.title(), request.description(), request.assigneeId()));
    }

    @GetMapping("/api/projects/{projectId}/tasks")
    public TaskPageResponse list(@AuthenticationPrincipal Jwt jwt, @PathVariable Long projectId,
                                   @RequestParam(required = false) TaskStatus status,
                                   @RequestParam(required = false) Long assigneeId,
                                   @RequestParam(required = false) String search,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be zero or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        if (assigneeId != null && assigneeId < 1) {
            throw new IllegalArgumentException("Assignee ID must be positive");
        }
        return TaskPageResponse.from(taskService.list(tenantUtil.extractUserId(jwt),
                tenantUtil.getSelectedTenantId(), projectId, status, assigneeId, search, page, size));
    }

    @GetMapping("/api/projects/{projectId}/tasks/{taskId}")
    public TaskResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long projectId, @PathVariable Long taskId) {
        return TaskResponse.from(taskService.get(tenantUtil.extractUserId(jwt), tenantUtil.getSelectedTenantId(), projectId, taskId));
    }

    @PutMapping("/api/tasks/{taskId}")
    public TaskResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long taskId, @Valid @RequestBody UpdateTaskRequest request) {
        return TaskResponse.from(taskService.update(tenantUtil.extractUserId(jwt), tenantUtil.getSelectedTenantId(),
                taskId, request.title(), request.description(), request.assigneeId(), request.version()));
    }

    @PatchMapping("/api/tasks/{taskId}/status")
    public TaskResponse transition(@AuthenticationPrincipal Jwt jwt, @PathVariable Long taskId, @Valid @RequestBody TransitionTaskRequest request) {
        return TaskResponse.from(taskService.transition(tenantUtil.extractUserId(jwt), tenantUtil.getSelectedTenantId(), taskId, request.status()));
    }

    @DeleteMapping("/api/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@AuthenticationPrincipal Jwt jwt, @PathVariable Long taskId) {
        taskService.archive(tenantUtil.extractUserId(jwt), tenantUtil.getSelectedTenantId(), taskId);
    }
}

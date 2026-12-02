package com.example.pms.task.controller;

import com.example.pms.task.dto.CreateTaskCommentRequest;
import com.example.pms.task.dto.TaskCommentPageResponse;
import com.example.pms.task.dto.TaskCommentResponse;
import com.example.pms.task.service.TaskCommentService;
import com.example.pms.utils.TenantUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tasks/{taskId}/comments")
@RequiredArgsConstructor
public class TaskCommentController {
    private final TaskCommentService commentService;
    private final TenantUtil tenantUtil;

    @GetMapping
    public TaskCommentPageResponse list(@AuthenticationPrincipal Jwt jwt, @PathVariable Long taskId,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "20") int size) {
        return TaskCommentPageResponse.from(commentService.list(tenantUtil.extractUserId(jwt),
                tenantUtil.getSelectedTenantId(), taskId, page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskCommentResponse add(@AuthenticationPrincipal Jwt jwt, @PathVariable Long taskId,
                                   @Valid @RequestBody CreateTaskCommentRequest request) {
        return TaskCommentResponse.from(commentService.add(tenantUtil.extractUserId(jwt),
                tenantUtil.getSelectedTenantId(), taskId, request.body()));
    }
}

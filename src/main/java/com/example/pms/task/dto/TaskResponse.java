package com.example.pms.task.dto;

import com.example.pms.task.entity.Task;
import com.example.pms.task.entity.TaskStatus;

public record TaskResponse(Long id, Long projectId, String title, String description,
                           TaskStatus status, Long assigneeId, long version) {
    public static TaskResponse from(Task task) {
        return new TaskResponse(task.getId(), task.getProject().getId(), task.getTitle(),
                task.getDescription(), task.getStatus(),
                task.getAssignee() == null ? null : task.getAssignee().getId(), task.getVersion());
    }
}

package com.example.pms.task.dto;

import com.example.pms.task.entity.TaskComment;

import java.time.Instant;

public record TaskCommentResponse(Long id, Long taskId, Long authorId, String authorEmail,
                                  String body, Instant createdAt) {
    public static TaskCommentResponse from(TaskComment comment) {
        return new TaskCommentResponse(comment.getId(), comment.getTask().getId(),
                comment.getAuthor().getId(), comment.getAuthor().getEmail(), comment.getBody(), comment.getCreatedAt());
    }
}

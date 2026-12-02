package com.example.pms.task.dto;

import com.example.pms.task.entity.TaskComment;
import org.springframework.data.domain.Page;

import java.util.List;

public record TaskCommentPageResponse(List<TaskCommentResponse> content, int page, int size,
                                      long totalElements, int totalPages, boolean first, boolean last) {
    public static TaskCommentPageResponse from(Page<TaskComment> comments) {
        return new TaskCommentPageResponse(comments.getContent().stream().map(TaskCommentResponse::from).toList(),
                comments.getNumber(), comments.getSize(), comments.getTotalElements(), comments.getTotalPages(),
                comments.isFirst(), comments.isLast());
    }
}

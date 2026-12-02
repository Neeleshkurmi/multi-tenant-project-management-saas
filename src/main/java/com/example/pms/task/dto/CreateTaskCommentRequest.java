package com.example.pms.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateTaskCommentRequest(@NotBlank(message = "Comment body is required")
                                       @Size(max = 4000, message = "Comment must not exceed 4000 characters")
                                       String body) { }

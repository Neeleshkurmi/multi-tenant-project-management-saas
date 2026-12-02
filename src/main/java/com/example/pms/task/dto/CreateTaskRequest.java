package com.example.pms.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateTaskRequest(
        @NotBlank(message = "Task title is required") @Size(max = 150) String title,
        @Size(max = 4000) String description,
        @Positive(message = "Assignee ID must be positive") Long assigneeId
) { }

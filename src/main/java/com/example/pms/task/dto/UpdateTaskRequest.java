package com.example.pms.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record UpdateTaskRequest(
        @NotBlank(message = "Task title is required") @Size(max = 150) String title,
        @Size(max = 4000) String description,
        @Positive(message = "Assignee ID must be positive") Long assigneeId,
        @PositiveOrZero(message = "Task version must be zero or greater") Long version
) { }

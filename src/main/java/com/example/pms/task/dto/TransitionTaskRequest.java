package com.example.pms.task.dto;

import com.example.pms.task.entity.TaskStatus;
import jakarta.validation.constraints.NotNull;

public record TransitionTaskRequest(@NotNull TaskStatus status) { }

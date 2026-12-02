package com.example.pms.project.dto;

import com.example.pms.project.entity.ProjectMemberRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ProjectMemberRequest(@NotNull @Positive Long userId, @NotNull ProjectMemberRole role) { }

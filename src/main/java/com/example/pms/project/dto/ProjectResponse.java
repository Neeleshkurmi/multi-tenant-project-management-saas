package com.example.pms.project.dto;

import com.example.pms.project.entity.ProjectStatus;

public record ProjectResponse(
            Long id,
            String name,
            ProjectStatus status
    ) {}
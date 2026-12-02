package com.example.pms.activity.dto;

import com.example.pms.activity.entity.ActivityEvent;
import com.example.pms.activity.entity.ActivityType;

import java.time.Instant;

public record ActivityResponse(Long id, Long projectId, Long taskId, Long actorId,
                               String actorEmail, ActivityType type, String summary, Instant createdAt) {
    public static ActivityResponse from(ActivityEvent event) {
        return new ActivityResponse(event.getId(), event.getProject().getId(),
                event.getTask() == null ? null : event.getTask().getId(), event.getActor().getId(),
                event.getActor().getEmail(), event.getType(), event.getSummary(), event.getCreatedAt());
    }
}

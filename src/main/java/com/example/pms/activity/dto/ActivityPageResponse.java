package com.example.pms.activity.dto;

import com.example.pms.activity.entity.ActivityEvent;
import org.springframework.data.domain.Page;

import java.util.List;

public record ActivityPageResponse(List<ActivityResponse> content, int page, int size,
                                   long totalElements, int totalPages, boolean first, boolean last) {
    public static ActivityPageResponse from(Page<ActivityEvent> events) {
        return new ActivityPageResponse(events.getContent().stream().map(ActivityResponse::from).toList(),
                events.getNumber(), events.getSize(), events.getTotalElements(), events.getTotalPages(),
                events.isFirst(), events.isLast());
    }
}

package com.example.pms.activity.controller;

import com.example.pms.activity.dto.ActivityPageResponse;
import com.example.pms.activity.service.ActivityHistoryService;
import com.example.pms.utils.TenantUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{projectId}/activity")
@RequiredArgsConstructor
public class ActivityHistoryController {
    private final ActivityHistoryService activityHistoryService;
    private final TenantUtil tenantUtil;

    @GetMapping
    public ActivityPageResponse list(@AuthenticationPrincipal Jwt jwt, @PathVariable Long projectId,
                                     @RequestParam(required = false) Long taskId,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return ActivityPageResponse.from(activityHistoryService.list(tenantUtil.extractUserId(jwt),
                tenantUtil.getSelectedTenantId(), projectId, taskId, page, size));
    }
}

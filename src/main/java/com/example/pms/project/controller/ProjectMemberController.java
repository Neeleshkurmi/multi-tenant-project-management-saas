package com.example.pms.project.controller;

import com.example.pms.project.dto.ProjectMemberPageResponse;
import com.example.pms.project.dto.ProjectMemberRequest;
import com.example.pms.project.dto.ProjectMemberResponse;
import com.example.pms.project.services.ProjectMemberService;
import com.example.pms.utils.TenantUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/projects/{projectId}/members")
@RequiredArgsConstructor
public class ProjectMemberController {
    private final ProjectMemberService memberService;
    private final TenantUtil tenantUtil;

    @GetMapping
    public ProjectMemberPageResponse list(@AuthenticationPrincipal Jwt jwt, @PathVariable Long projectId,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return ProjectMemberPageResponse.from(memberService.list(tenantUtil.extractUserId(jwt),
                tenantUtil.getSelectedTenantId(), projectId, page, size));
    }

    @PutMapping
    @ResponseStatus(HttpStatus.OK)
    public ProjectMemberResponse addOrUpdate(@AuthenticationPrincipal Jwt jwt, @PathVariable Long projectId,
                                             @Valid @RequestBody ProjectMemberRequest request) {
        return ProjectMemberResponse.from(memberService.add(tenantUtil.extractUserId(jwt),
                tenantUtil.getSelectedTenantId(), projectId, request.userId(), request.role()));
    }

    @DeleteMapping("/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal Jwt jwt, @PathVariable Long projectId, @PathVariable Long userId) {
        memberService.remove(tenantUtil.extractUserId(jwt), tenantUtil.getSelectedTenantId(), projectId, userId);
    }
}

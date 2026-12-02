package com.example.pms.project.dto;

import com.example.pms.project.entity.ProjectMemberRole;
import com.example.pms.project.entity.ProjectMembership;

public record ProjectMemberResponse(Long userId, String email, ProjectMemberRole role) {
    public static ProjectMemberResponse from(ProjectMembership membership) {
        return new ProjectMemberResponse(membership.getUser().getId(), membership.getUser().getEmail(), membership.getRole());
    }
}

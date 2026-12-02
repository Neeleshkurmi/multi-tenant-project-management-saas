package com.example.pms.project.dto;

import com.example.pms.project.entity.ProjectMembership;
import org.springframework.data.domain.Page;

import java.util.List;

public record ProjectMemberPageResponse(List<ProjectMemberResponse> content, int page, int size,
                                        long totalElements, int totalPages, boolean first, boolean last) {
    public static ProjectMemberPageResponse from(Page<ProjectMembership> members) {
        return new ProjectMemberPageResponse(members.getContent().stream().map(ProjectMemberResponse::from).toList(),
                members.getNumber(), members.getSize(), members.getTotalElements(), members.getTotalPages(),
                members.isFirst(), members.isLast());
    }
}

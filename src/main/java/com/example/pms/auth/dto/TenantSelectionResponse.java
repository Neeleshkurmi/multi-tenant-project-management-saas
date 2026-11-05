package com.example.pms.auth.dto;

public record TenantSelectionResponse(
            String accessToken,
            String tokenType,
            long expiresIn,
            Long tenantId,
            String organizationName,
            String role) {
    }
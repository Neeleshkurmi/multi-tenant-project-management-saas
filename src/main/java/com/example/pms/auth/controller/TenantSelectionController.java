
package com.example.pms.auth.controller;

import com.example.pms.auth.dto.SelectTenantRequest;
import com.example.pms.auth.dto.TenantSelectionResponse;
import com.example.pms.auth.service.TenantSelectionService;
import com.example.pms.auth.utils.TokenService;
import com.example.pms.tenant.entity.TenantMembership;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

import java.util.Objects;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class TenantSelectionController {

    private final TenantSelectionService tenantSelectionService;
    private final TokenService tokenService;

    @PostMapping("/select-tenant")
    public TenantSelectionResponse selectTenant(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SelectTenantRequest request) {

        if (jwt == null) {
            throw new AuthenticationCredentialsNotFoundException("Authentication is required");
        }

        Long userId = Long.valueOf(Objects.requireNonNull(jwt.getSubject()));

        TenantMembership membership = tenantSelectionService.validateMembership(
                userId, request.tenantId());

        String email = Objects.requireNonNull(jwt.getClaimAsString("email"));
        return tokenService.createTenantResponse(userId, email, membership);
    }
}

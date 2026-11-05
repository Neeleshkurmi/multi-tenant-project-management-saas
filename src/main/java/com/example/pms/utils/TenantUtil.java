package com.example.pms.utils;

import com.example.pms.tenant.context.TenantContext;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class TenantUtil {
    public String getSelectedTenantId() {
        return TenantContext.getTenantId();
    }

    public Long extractUserId(Jwt jwt) {
        if (jwt == null || jwt.getSubject() == null) {
            throw new AccessDeniedException("Authentication is required");
        }

        try {
            return Long.valueOf(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AccessDeniedException("Invalid authenticated user");
        }
    }

    public Long extractTenantId(Jwt jwt) {
        if (jwt == null) {
            throw new AccessDeniedException("Authentication is required");
        }

        Object tenantClaim = jwt.getClaims().get("tenant_id");
        if (tenantClaim == null) {
            throw new AccessDeniedException(
                    "A tenant-scoped authentication token is required"
            );
        }

        try {
            return Long.valueOf(tenantClaim.toString());
        } catch (NumberFormatException exception) {
            throw new AccessDeniedException("Invalid tenant in authenticated token");
        }
    }
}

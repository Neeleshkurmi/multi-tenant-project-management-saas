package com.example.pms.auth.utils;

import com.example.pms.auth.dto.AuthResponse;
import com.example.pms.auth.dto.TenantSelectionResponse;
import com.example.pms.tenant.entity.TenantMembership;
import com.example.pms.user.entity.AppUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
public class TokenService {

    private final JwtEncoder jwtEncoder;
    private final long tokenLifetimeSeconds;

    public TokenService(
            JwtEncoder jwtEncoder,
            @Value("${security.jwt.expiration-seconds:3600}") long tokenLifetimeSeconds) {
        this.jwtEncoder = jwtEncoder;
        this.tokenLifetimeSeconds = tokenLifetimeSeconds;
    }

    public AuthResponse createIdentityResponse(
            AppUser user,
            List<TenantMembership> memberships) {
        String token = encodeToken(user.getId().toString(), user.getEmail(), null);

        List<AuthResponse.TenantInfo> tenants = memberships.stream()
                .map(membership -> new AuthResponse.TenantInfo(
                        membership.getTenant().getId(),
                        membership.getTenant().getName(),
                        membership.getRole().name()))
                .toList();

        return new AuthResponse(
                token,
                "Bearer",
                tokenLifetimeSeconds,
                user.getId(),
                user.getEmail(),
                tenants);
    }

    public TenantSelectionResponse createTenantResponse(
            Long userId,
            String email,
            TenantMembership membership) {
        String token = encodeToken(
                userId.toString(),
                email,
                membership);

        return new TenantSelectionResponse(
                token,
                "Bearer",
                tokenLifetimeSeconds,
                membership.getTenant().getId(),
                membership.getTenant().getName(),
                membership.getRole().name());
    }

    private String encodeToken(
            String userId,
            String email,
            TenantMembership membership) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("pms-api")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(tokenLifetimeSeconds))
                .subject(userId)
                .claim("email", email);

        if (membership != null) {
            claims.claim("tenant_id", membership.getTenant().getId())
                    .claim("role", membership.getRole().name());
        }

        JwsHeader jwsHeader = JwsHeader.with(MacAlgorithm.HS256).build();
        return encode(claims.build(), jwsHeader);
    }

    private String encode(JwtClaimsSet claims, JwsHeader header) {
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}

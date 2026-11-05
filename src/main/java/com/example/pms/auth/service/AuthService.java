
package com.example.pms.auth.service;

import com.example.pms.auth.dto.AuthResponse;
import com.example.pms.auth.dto.LoginRequest;
import com.example.pms.auth.dto.RegisterRequest;
import com.example.pms.auth.exception.DuplicateEmailException;
import com.example.pms.auth.utils.TokenService;
import com.example.pms.tenant.entity.Tenant;
import com.example.pms.tenant.entity.TenantMembership;
import com.example.pms.tenant.entity.TenantRole;
import com.example.pms.tenant.repository.TenantMembershipRepository;
import com.example.pms.tenant.repository.TenantRepository;
import com.example.pms.user.entity.AppUser;
import com.example.pms.user.repository.AppUserRepository;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/*AuthService -> this class applies the business logic and validation checks onto
*                the auth request
*/

@Service
public class AuthService {

    private final AppUserRepository appUserRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final TenantMembershipRepository tenantMembershipRepository;

    public AuthService(
        AppUserRepository appUserRepository,
        TenantMembershipRepository tenantMembershipRepository,
        PasswordEncoder passwordEncoder,
        TokenService tokenService,
        TenantRepository tenantRepository) {
            this.appUserRepository = appUserRepository;
            this.tenantMembershipRepository = tenantMembershipRepository;
            this.passwordEncoder = passwordEncoder;
            this.tokenService = tokenService;
            this.tenantRepository = tenantRepository;
    }


    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedEmail =
                request.email().trim().toLowerCase(Locale.ROOT);

        if (appUserRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateEmailException();
        }

        String passwordHash = passwordEncoder.encode(request.password());

        AppUser user;
        try {
            user = appUserRepository.saveAndFlush(
                    new AppUser(normalizedEmail, passwordHash));
        } catch (DataIntegrityViolationException exception) {
            // At this point the user insert is the only write that has occurred;
            // the unique email constraint is the expected concurrent conflict.
            throw new DuplicateEmailException();
        }

        Tenant tenant = tenantRepository.save(
                new Tenant(request.organizationName()));

        TenantMembership membership = tenantMembershipRepository.save(
                new TenantMembership(user, tenant, TenantRole.OWNER));


        return tokenService.createIdentityResponse(user, List.of(membership));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email()
                .trim()
                .toLowerCase(Locale.ROOT);

        AppUser user = appUserRepository.findByEmail(normalizedEmail)
                .orElseThrow(() ->
                        new BadCredentialsException("Invalid email or password"));

        if (!user.isEnabled()
                || !passwordEncoder.matches(
                request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        List<TenantMembership> memberships =
                tenantMembershipRepository.findAllByUser_Id(user.getId());

        return tokenService.createIdentityResponse(user, memberships);
    }
}

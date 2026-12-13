package com.aicte.apaar.auth.security;

import com.aicte.apaar.auth.entity.Role;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Provides institution-level tenant isolation checks for Spring Security @PreAuthorize expressions.
 */
@Service("tenantSecurity")
public class TenantSecurityService {

    public boolean canAccessInstitution(UUID institutionId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
            return false;
        }
        if (principal.getRole() == Role.SUPER_ADMIN) {
            return true;
        }
        if (principal.getRole() == Role.COLLEGE_ADMINISTRATION) {
            return institutionId != null && institutionId.equals(principal.getInstitutionId());
        }
        return false;
    }

    public boolean isOwner(UUID userId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
            return false;
        }
        return principal.getRole() == Role.SUPER_ADMIN || principal.getId().equals(userId);
    }
}

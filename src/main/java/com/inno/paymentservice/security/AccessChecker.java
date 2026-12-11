package com.inno.paymentservice.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component("accessChecker")
public class AccessChecker {

    public boolean isSelf(Long userId) {
        Long currentUserId = findCurrentUserId();
        return currentUserId != null && Objects.equals(currentUserId, userId);
    }

    public Long currentUserId() {
        Long current = findCurrentUserId();
        if (current == null) {
            throw new AccessDeniedException("Token does not contain userId");
        }
        return current;
    }

    public Long resolveUserFilter(Long requestedUserId){
        return isAdmin() ? requestedUserId : currentUserId();
    }

    private boolean isAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
    }

    private Long findCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt
                && jwt.getClaim("userId") instanceof Number userId) {

            return userId.longValue();
        }

        return null;

    }
}

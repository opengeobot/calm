package com.calm.backend.security;

import org.springframework.stereotype.Component;

@Component
public class RoleGuard {

    public void requireRole(String role, String... allowed) {
        if (hasRole(role, allowed)) {
            return;
        }
        throw new IllegalArgumentException("FORBIDDEN");
    }

    public boolean hasRole(String role, String... allowed) {
        if (role == null) {
            return false;
        }
        for (String item : allowed) {
            if (item.equalsIgnoreCase(role)) {
                return true;
            }
        }
        return false;
    }
}


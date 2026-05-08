package com.calm.backend.security;

import org.springframework.stereotype.Component;

@Component
public class RoleGuard {

    public void requireRole(String role, String... allowed) {
        for (String item : allowed) {
            if (item.equalsIgnoreCase(role)) {
                return;
            }
        }
        throw new IllegalArgumentException("FORBIDDEN");
    }
}


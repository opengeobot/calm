package com.calm.backend.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RoleGuardTests {

    private final RoleGuard roleGuard = new RoleGuard();

    @Test
    void requireRoleShouldPassWhenRoleAllowed() {
        assertDoesNotThrow(() -> roleGuard.requireRole("ADMIN", "ADMIN", "OPERATOR"));
    }

    @Test
    void requireRoleShouldThrowWhenRoleForbidden() {
        IllegalArgumentException error = assertThrows(
            IllegalArgumentException.class,
            () -> roleGuard.requireRole("VIEWER", "ADMIN")
        );
        assertTrue("FORBIDDEN".equals(error.getMessage()));
    }

    @Test
    void hasRoleShouldMatchIgnoreCase() {
        assertTrue(roleGuard.hasRole("operator", "OPERATOR"));
        assertFalse(roleGuard.hasRole(null, "ADMIN"));
    }
}

package dev.coreledger.ledger.security;

import dev.coreledger.ledger.user.Role;
import java.util.UUID;

/** The user making the current request, read from their access token. */
public record AuthenticatedUser(UUID id, String email, Role role) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isStaff() {
        return role.isStaff();
    }
}

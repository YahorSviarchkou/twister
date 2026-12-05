package com.twister.domain.access;

import java.util.Objects;
import java.util.Set;

/** The signed-in staff member a use case acts for, with the roles they held when they signed in. */
public record Actor(UserId userId, String displayName, Set<Role> roles) {

    public Actor {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(displayName, "displayName");
        roles = Set.copyOf(roles);
        if (roles.isEmpty()) {
            throw new IllegalArgumentException("An actor has at least one role");
        }
    }

    public boolean has(Role role) {
        return roles.contains(role);
    }
}

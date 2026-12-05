package com.twister.domain.access;

import java.util.Objects;

/** The signed-in staff member a use case acts for. Roles and permissions come with the access work. */
public record Actor(UserId userId, String displayName) {

    public Actor {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(displayName, "displayName");
    }
}

package com.twister.domain.access;

import java.util.Objects;

public record AccessSettings(SignInMode mode, long version) {

    public AccessSettings {
        Objects.requireNonNull(mode, "mode");
    }

    public static AccessSettings defaults() {
        return new AccessSettings(SignInMode.PIN, 0);
    }
}

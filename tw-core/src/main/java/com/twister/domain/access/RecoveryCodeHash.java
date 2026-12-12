package com.twister.domain.access;

import java.util.Objects;

/** A stored recovery code hash with the prefix of its algorithm. */
public record RecoveryCodeHash(String value) {

    public RecoveryCodeHash {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("A recovery code hash cannot be blank");
        }
    }

    @Override
    public String toString() {
        return "RecoveryCodeHash[****]";
    }
}

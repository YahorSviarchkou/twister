package com.twister.domain.access;

import java.util.Objects;

/** A stored PIN hash with the prefix of its algorithm. Kept out of logs like the PIN itself. */
public record PinHash(String value) {

    public PinHash {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("A PIN hash cannot be blank");
        }
    }

    @Override
    public String toString() {
        return "PinHash[****]";
    }
}

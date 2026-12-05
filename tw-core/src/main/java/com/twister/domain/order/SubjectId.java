package com.twister.domain.order;

import java.util.Objects;
import java.util.UUID;

/**
 * The repaired thing as the order knows it: an opaque id resolved by the {@code vehicle} package. The order never
 * depends on what kind of vehicle it is (see tw-docs/adr/0005).
 */
public record SubjectId(UUID value) {

    public SubjectId {
        Objects.requireNonNull(value, "value");
    }
}

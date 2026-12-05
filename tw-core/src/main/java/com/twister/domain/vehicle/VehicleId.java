package com.twister.domain.vehicle;

import com.twister.domain.order.SubjectId;
import java.util.Objects;
import java.util.UUID;

/** Identifies a vehicle; an order knows the same value as its {@link SubjectId} (see tw-docs/adr/0005). */
public record VehicleId(UUID value) {

    public VehicleId {
        Objects.requireNonNull(value, "value");
    }

    public static VehicleId newId() {
        return new VehicleId(UUID.randomUUID());
    }

    /** The vehicle an order was opened for. */
    public static VehicleId of(SubjectId subject) {
        return new VehicleId(subject.value());
    }

    /** How an order refers to this vehicle. */
    public SubjectId asSubject() {
        return new SubjectId(value);
    }
}

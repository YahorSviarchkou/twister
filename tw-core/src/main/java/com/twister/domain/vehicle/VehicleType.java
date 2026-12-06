package com.twister.domain.vehicle;

import com.twister.domain.reference.Reference;

/**
 * Bike, kick scooter, e-scooter: reference data, so a new type is a record, not new code. The name is a stable code
 * ({@code BIKE}, {@code KICK_SCOOTER}, {@code E_SCOOTER} are seeded), shown through the message key
 * {@code vehicle.type.<code>}; a type without a key shows its name.
 */
public class VehicleType extends Reference {

    // The inherited equals compares fields only; without this a type and a brand with the same name would be equal.
    @Override
    protected boolean canEqual(Object other) {
        return other instanceof VehicleType;
    }
}

package com.twister.domain.vehicle;

import com.twister.domain.reference.Reference;

/** Bike, kick scooter, e-scooter: reference data, so a new type is a record, not new code. */
public class VehicleType extends Reference {

    // The inherited equals compares fields only; without this a type and a brand with the same name would be equal.
    @Override
    protected boolean canEqual(Object other) {
        return other instanceof VehicleType;
    }
}

package com.twister.domain.vehicle;

import com.twister.domain.reference.CompositeReference;

/**
 * A bike, kick scooter or e-scooter brought for repair. Vehicle-specific concepts live in this package; order, work
 * item, stock and billing code must not import it (tw-docs/adr/0005).
 */
public class Vehicle extends CompositeReference<VehicleType, VehicleBrand> {

    // The inherited equals compares fields only; this keeps a vehicle from equalling another reference type.
    @Override
    protected boolean canEqual(Object other) {
        return other instanceof Vehicle;
    }
}

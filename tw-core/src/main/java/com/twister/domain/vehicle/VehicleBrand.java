package com.twister.domain.vehicle;

import com.twister.domain.reference.Reference;

public class VehicleBrand extends Reference {

    // The inherited equals compares fields only; without this a type and a brand with the same name would be equal.
    @Override
    protected boolean canEqual(Object other) {
        return other instanceof VehicleBrand;
    }
}

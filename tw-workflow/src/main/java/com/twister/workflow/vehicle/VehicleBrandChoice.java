package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleBrand;

/** A vehicle brand to pick, by the name it was added with. */
public record VehicleBrandChoice(long id, String name) {

    static VehicleBrandChoice of(VehicleBrand brand) {
        return new VehicleBrandChoice(brand.getId(), brand.getName());
    }
}

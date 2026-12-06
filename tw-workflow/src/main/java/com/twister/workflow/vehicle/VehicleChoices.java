package com.twister.workflow.vehicle;

import java.util.List;

/**
 * The vehicle types and brands to pick from.
 *
 * @param types in the order they were added, the seeded ones first
 * @param brands by name
 */
public record VehicleChoices(List<VehicleTypeChoice> types, List<VehicleBrandChoice> brands) {

    public VehicleChoices {
        types = List.copyOf(types);
        brands = List.copyOf(brands);
    }
}

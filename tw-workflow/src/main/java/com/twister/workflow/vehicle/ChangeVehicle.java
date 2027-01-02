package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleId;

/**
 * The front desk corrects a registered vehicle. Every detail is replaced, by the same rules as {@link RegisterVehicle};
 * the owner stays. Receipts and tags printed from now on show the new details, also those of earlier orders.
 *
 * @param version of the vehicle the front desk saw
 */
public record ChangeVehicle(
        VehicleId id,
        long version,
        String name,
        String description,
        String model,
        Integer issueYear,
        Long typeId,
        Long brandId,
        String serialNumber,
        String colour) {}

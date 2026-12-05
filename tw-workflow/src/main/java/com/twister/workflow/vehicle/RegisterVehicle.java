package com.twister.workflow.vehicle;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Country;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleType;

/**
 * The front desk registers a customer's vehicle, so that orders can be opened for it.
 *
 * @param owner the customer the vehicle belongs to
 * @param name unique among all vehicles
 * @param type as picked from the reference data, or {@code null}; the same for brand and country
 */
public record RegisterVehicle(
        CustomerId owner,
        String name,
        String description,
        String model,
        Integer issueYear,
        VehicleType type,
        VehicleBrand brand,
        Country country,
        String sku,
        String url) {}

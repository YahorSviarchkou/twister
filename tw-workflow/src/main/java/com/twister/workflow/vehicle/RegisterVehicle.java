package com.twister.workflow.vehicle;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Country;

/**
 * The front desk registers a customer's vehicle, so that orders can be opened for it.
 *
 * @param owner the customer the vehicle belongs to
 * @param name unique among all vehicles
 * @param typeId a type of {@link ListVehicleChoices}, or {@code null}; the same for the brand
 * @param country as picked from the reference data, or {@code null}
 */
public record RegisterVehicle(
        CustomerId owner,
        String name,
        String description,
        String model,
        Integer issueYear,
        Long typeId,
        Long brandId,
        Country country,
        String sku,
        String url) {}

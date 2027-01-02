package com.twister.workflow.vehicle;

import com.twister.domain.customer.CustomerId;

/**
 * The front desk registers a customer's vehicle, so that orders can be opened for it.
 *
 * @param owner the customer the vehicle belongs to
 * @param name required; it may repeat, the forms only warn about a name the customer already has
 * @param typeId a type of {@link ListVehicleChoices}, or {@code null}; the same for the brand
 * @param serialNumber the serial or frame number, or {@code null}
 */
public record RegisterVehicle(
        CustomerId owner,
        String name,
        String description,
        String model,
        Integer issueYear,
        Long typeId,
        Long brandId,
        String serialNumber,
        String colour) {}

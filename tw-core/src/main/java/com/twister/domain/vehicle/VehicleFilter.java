package com.twister.domain.vehicle;

import com.twister.domain.customer.CustomerId;

/**
 * Search criteria for vehicles; {@code null} fields do not filter.
 *
 * @param serialNumber a part of the serial number, ignoring case, spaces and hyphens
 */
public record VehicleFilter(
        String name,
        String model,
        Long brandId,
        Long vehicleTypeId,
        Integer issueYear,
        String serialNumber,
        CustomerId owner) {

    /** Every vehicle of this customer. */
    public static VehicleFilter ownedBy(CustomerId owner) {
        return new VehicleFilter(null, null, null, null, null, null, owner);
    }

    /** Every vehicle whose serial number contains this. */
    public static VehicleFilter withSerialNumber(String part) {
        return new VehicleFilter(null, null, null, null, null, part, null);
    }
}

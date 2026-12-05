package com.twister.domain.vehicle;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Country;
import java.util.Objects;

/**
 * A bike, kick scooter or e-scooter of one customer, brought for repair. Vehicle-specific concepts live in this
 * package; order, work item, stock and billing code must not import it (tw-docs/adr/0005).
 *
 * @param owner the customer the vehicle belongs to
 * @param type bike, kick scooter or e-scooter, as reference data
 */
// TODO(discuss): name (unique among all vehicles), sku and url come from the catalogue-like reference this class used
//  to extend. Does an owned vehicle need them, or rather a frame or serial number?
public record Vehicle(
        VehicleId id,
        CustomerId owner,
        String name,
        String description,
        String model,
        Integer issueYear,
        VehicleType type,
        VehicleBrand brand,
        Country country,
        String sku,
        String url) {

    public Vehicle {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(owner, "owner");
    }
}

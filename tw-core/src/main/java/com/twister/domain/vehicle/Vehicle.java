package com.twister.domain.vehicle;

import com.twister.domain.customer.CustomerId;
import java.util.Objects;

/**
 * A bike, kick scooter or e-scooter of one customer, brought for repair. Vehicle-specific concepts live in this
 * package; order, work item, stock and billing code must not import it (tw-docs/adr/0005).
 *
 * @param owner the customer the vehicle belongs to
 * @param name how the workshop tells it apart; customers may have vehicles of the same name
 * @param serialNumber the serial or frame number, {@code null} if not given; the same for the other details
 * @param type bike, kick scooter or e-scooter, as reference data
 * @param version the number of stored changes this copy was read after, zero for one not stored yet; storage refuses a
 *     copy that is out of date
 */
public record Vehicle(
        VehicleId id,
        CustomerId owner,
        String name,
        String description,
        String model,
        Integer issueYear,
        VehicleType type,
        VehicleBrand brand,
        String serialNumber,
        String colour,
        long version) {

    public Vehicle {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(owner, "owner");
    }

    /** A vehicle registered now, with details that were just checked. */
    public static Vehicle register(CustomerId owner, VehicleDetails details, VehicleType type, VehicleBrand brand) {
        return of(VehicleId.newId(), owner, details, type, brand, 0);
    }

    /**
     * The same vehicle with every detail replaced by what was typed and just checked.
     *
     * @param seen the version the person saw while typing
     */
    public Vehicle change(VehicleDetails details, VehicleType type, VehicleBrand brand, long seen) {
        return of(id, owner, details, type, brand, seen);
    }

    private static Vehicle of(
            VehicleId id,
            CustomerId owner,
            VehicleDetails details,
            VehicleType type,
            VehicleBrand brand,
            long version) {
        return new Vehicle(
                id,
                owner,
                details.name(),
                details.description(),
                details.model(),
                details.issueYear(),
                type,
                brand,
                details.serialNumber(),
                details.colour(),
                version);
    }
}

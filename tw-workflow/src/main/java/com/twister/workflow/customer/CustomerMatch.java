package com.twister.workflow.customer;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A row of the customer search: who the customer is, their vehicles and their visits, flat for a list.
 *
 * @param lastVisit {@code null} for a customer without orders, see {@link Visits#last()}
 * @param version what {@link UpdateCustomer} needs to notice a newer change
 */
public record CustomerMatch(
        CustomerId id,
        String surname,
        String name,
        String patronymic,
        String phone,
        String email,
        List<OwnedVehicle> vehicles,
        int orderCount,
        Instant lastVisit,
        long version) {

    public CustomerMatch {
        vehicles = List.copyOf(vehicles);
    }

    /** Surname, name and patronymic, as the workshops of the first markets write them. */
    // TODO(tw-60): English-speaking workshops write the name first; should the screen order the parts by locale?
    public String fullName() {
        return Stream.of(surname, name, patronymic).filter(Objects::nonNull).collect(Collectors.joining(" "));
    }

    /**
     * One vehicle of the customer.
     *
     * @param type the name of the vehicle type, {@code null} if not given; the same for the other details
     * @param version what {@link com.twister.workflow.vehicle.ChangeVehicle} needs to notice a newer change
     */
    public record OwnedVehicle(
            VehicleId id,
            String name,
            String type,
            String brand,
            String model,
            Integer issueYear,
            String colour,
            String serialNumber,
            String description,
            long version) {}
}

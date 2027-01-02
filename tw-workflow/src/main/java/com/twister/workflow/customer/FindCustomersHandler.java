package com.twister.workflow.customer;

import com.twister.domain.access.Permission;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.Digits;
import com.twister.workflow.shared.SerialNumbers;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.vehicle.VehicleDao;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.transaction.annotation.Transactional;

/** Finds customers for intake with what the front desk needs to pick one: their vehicles and visits. */
@UseCase
public class FindCustomersHandler {

    private final CustomerDao customers;
    private final VehicleDao vehicles;
    private final CustomerMatches matches;
    private final CurrentActor actor;
    private final AccessPolicy access;

    public FindCustomersHandler(
            CustomerDao customers,
            VehicleDao vehicles,
            CustomerVisits visits,
            CurrentActor actor,
            AccessPolicy access) {
        this.customers = customers;
        this.vehicles = vehicles;
        this.matches = new CustomerMatches(vehicles, visits);
        this.actor = actor;
        this.access = access;
    }

    /**
     * @return at most the limit of customers: first the owners of vehicles with exactly this serial number, then those
     *     found by phone or name and those with a part of a serial number. A text with letters is rather a number on a
     *     vehicle than a phone, so there the parts come before the phones. Each group is by surname and name.
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view customers
     */
    @Transactional(readOnly = true)
    public List<CustomerMatch> handle(FindCustomers query) {
        access.require(actor.current(), Permission.CUSTOMER_VIEW);
        String text = query.query() == null ? "" : query.query().strip();
        if (text.isEmpty()) {
            return List.of();
        }
        String digits = Digits.of(text);
        var filter = digits.isEmpty() ? new CustomerFilter(text, null) : new CustomerFilter(null, digits);
        List<Customer> byPhoneOrName = customers.find(filter, query.limit());
        List<Vehicle> numbered = vehiclesNumbered(text);
        String key = SerialNumbers.key(text);
        List<Customer> exact =
                ownersOf(numbered.stream().filter(vehicle -> key.equals(SerialNumbers.key(vehicle.serialNumber()))));
        List<Customer> partial = SerialNumbers.maybePartOf(text) ? ownersOf(numbered.stream()) : List.of();
        boolean letters = text.codePoints().anyMatch(Character::isLetter);
        return matches.of(Stream.of(exact, letters ? partial : byPhoneOrName, letters ? byPhoneOrName : partial)
                .flatMap(List::stream)
                .distinct()
                .limit(query.limit())
                .toList());
    }

    private List<Vehicle> vehiclesNumbered(String text) {
        // Without this a lone hyphen would be a part of every number.
        return SerialNumbers.key(text).isEmpty() ? List.of() : vehicles.find(VehicleFilter.withSerialNumber(text));
    }

    private List<Customer> ownersOf(Stream<Vehicle> owned) {
        return owned.map(Vehicle::owner)
                .distinct()
                .flatMap(owner -> customers.findById(owner).stream())
                .sorted(Comparator.comparing(Customer::surname)
                        .thenComparing(Customer::name)
                        .thenComparing(customer -> customer.id().value().toString()))
                .toList();
    }
}

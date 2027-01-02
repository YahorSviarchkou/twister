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
     * @return at most the limit of customers, by surname and name; the owners of vehicles found by their serial number
     *     come after those found by phone, or alone if the text has letters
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
        if (digits.isEmpty()) {
            return matches.of(customers.find(new CustomerFilter(text, null), query.limit()));
        }
        List<Customer> bySerialNumber = ownersBySerialNumber(text);
        // A phone has no letters, so the digits of a serial number that was found say nothing about phones.
        if (!bySerialNumber.isEmpty() && text.codePoints().anyMatch(Character::isLetter)) {
            return matches.of(bySerialNumber.stream().limit(query.limit()).toList());
        }
        List<Customer> byPhone = customers.find(new CustomerFilter(null, digits), query.limit());
        return matches.of(Stream.concat(byPhone.stream(), bySerialNumber.stream())
                .distinct()
                .limit(query.limit())
                .toList());
    }

    private List<Customer> ownersBySerialNumber(String text) {
        if (!SerialNumbers.maybeIn(text)) {
            return List.of();
        }
        return vehicles.find(VehicleFilter.withSerialNumber(text)).stream()
                .map(Vehicle::owner)
                .distinct()
                .flatMap(owner -> customers.findById(owner).stream())
                .sorted(Comparator.comparing(Customer::surname).thenComparing(Customer::name))
                .toList();
    }
}

package com.twister.workflow.customer;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Reference;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.vehicle.VehicleDao;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Turns customers into {@link CustomerMatch} rows with their vehicles and visits, for the search and the customer card.
 * Customer code may know vehicles (only order code may not, tw-docs/adr/0005), but not orders, so the visits come
 * through {@link CustomerVisits}.
 */
class CustomerMatches {

    private final VehicleDao vehicles;
    private final CustomerVisits visits;

    CustomerMatches(VehicleDao vehicles, CustomerVisits visits) {
        this.vehicles = vehicles;
        this.visits = visits;
    }

    /** The rows in the order of the customers. */
    List<CustomerMatch> of(Collection<Customer> customers) {
        if (customers.isEmpty()) {
            return List.of();
        }
        Map<CustomerId, Visits> visitsById =
                visits.forCustomers(customers.stream().map(Customer::id).toList());
        return customers.stream()
                .map(customer -> match(customer, visitsById.getOrDefault(customer.id(), Visits.NONE)))
                .toList();
    }

    // One query per customer: the callers keep the list short.
    private CustomerMatch match(Customer customer, Visits visits) {
        List<OwnedVehicle> owned = vehicles.find(VehicleFilter.ownedBy(customer.id())).stream()
                .map(CustomerMatches::owned)
                .toList();
        return new CustomerMatch(
                customer.id(),
                customer.surname(),
                customer.name(),
                customer.patronymic(),
                customer.phone(),
                customer.email(),
                owned,
                visits.orders(),
                visits.last(),
                customer.version());
    }

    private static OwnedVehicle owned(Vehicle vehicle) {
        return new OwnedVehicle(
                vehicle.id(),
                vehicle.name(),
                nameOf(vehicle.type()),
                nameOf(vehicle.brand()),
                vehicle.model(),
                vehicle.issueYear(),
                vehicle.colour(),
                vehicle.serialNumber(),
                vehicle.description(),
                vehicle.version());
    }

    private static String nameOf(Reference reference) {
        return reference == null ? null : reference.getName();
    }
}

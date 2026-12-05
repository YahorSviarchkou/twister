package com.twister.workflow.customer;

import com.twister.domain.access.Permission;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Reference;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.vehicle.VehicleDao;
import java.util.List;
import java.util.Map;

/**
 * Finds customers for intake with what the front desk needs to pick one: their vehicles and visits. Customer code may
 * know vehicles (only order code may not, tw-docs/adr/0005), but not orders, so the visits come through
 * {@link CustomerVisits}.
 */
@UseCase
public class FindCustomersHandler {

    private final CustomerDao customers;
    private final VehicleDao vehicles;
    private final CustomerVisits visits;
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
        this.visits = visits;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @return at most the limit of customers, by surname and name
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view customers
     */
    public List<CustomerMatch> handle(FindCustomers query) {
        access.require(actor.current(), Permission.CUSTOMER_VIEW);
        String text = query.query() == null ? "" : query.query().strip();
        if (text.isEmpty()) {
            return List.of();
        }
        String digits = Phones.digits(text);
        var filter = digits.isEmpty() ? new CustomerFilter(text, null) : new CustomerFilter(null, digits);
        List<Customer> found = customers.find(filter, query.limit());
        if (found.isEmpty()) {
            return List.of();
        }
        Map<CustomerId, Visits> visitsById =
                visits.forCustomers(found.stream().map(Customer::id).toList());
        return found.stream()
                .map(customer -> match(customer, visitsById.getOrDefault(customer.id(), Visits.NONE)))
                .toList();
    }

    // One query per customer: the limit keeps the list short.
    private CustomerMatch match(Customer customer, Visits visits) {
        List<OwnedVehicle> owned =
                vehicles.find(new VehicleFilter(null, null, null, null, null, null, customer.id())).stream()
                        .map(FindCustomersHandler::owned)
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
                visits.last());
    }

    private static OwnedVehicle owned(Vehicle vehicle) {
        return new OwnedVehicle(
                vehicle.id(), vehicle.name(), nameOf(vehicle.type()), nameOf(vehicle.brand()), vehicle.model());
    }

    private static String nameOf(Reference reference) {
        return reference == null ? null : reference.getName();
    }
}

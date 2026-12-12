package com.twister.workflow.customer;

import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.vehicle.VehicleDao;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ShowCustomerHandler {

    private final CustomerDao customers;
    private final CustomerMatches matches;
    private final CurrentActor actor;
    private final AccessPolicy access;

    public ShowCustomerHandler(
            CustomerDao customers,
            VehicleDao vehicles,
            CustomerVisits visits,
            CurrentActor actor,
            AccessPolicy access) {
        this.customers = customers;
        this.matches = new CustomerMatches(vehicles, visits);
        this.actor = actor;
        this.access = access;
    }

    /**
     * The customer as the search shows them, with their vehicles and visits.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view customers
     * @throws NotFoundException if the customer is not registered
     */
    @Transactional(readOnly = true)
    public CustomerMatch handle(ShowCustomer query) {
        access.require(actor.current(), Permission.CUSTOMER_VIEW);
        var customer = customers
                .findById(query.customer())
                .orElseThrow(() -> new NotFoundException("customer", query.customer()));
        return matches.of(List.of(customer)).getFirst();
    }
}

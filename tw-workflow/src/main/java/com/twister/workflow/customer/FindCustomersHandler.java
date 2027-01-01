package com.twister.workflow.customer;

import com.twister.domain.access.Permission;
import com.twister.domain.customer.CustomerFilter;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.Digits;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.vehicle.VehicleDao;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

/** Finds customers for intake with what the front desk needs to pick one: their vehicles and visits. */
@UseCase
public class FindCustomersHandler {

    private final CustomerDao customers;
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
        this.matches = new CustomerMatches(vehicles, visits);
        this.actor = actor;
        this.access = access;
    }

    /**
     * @return at most the limit of customers, by surname and name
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
        return matches.of(customers.find(filter, query.limit()));
    }
}

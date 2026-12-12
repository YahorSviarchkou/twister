package com.twister.workflow.customer;

import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.vehicle.VehicleDao;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lists every customer a page at a time, the most recent first: who came last, or registered last if they have not
 * come yet, is on top. The rows are the same as the search's.
 */
@UseCase
public class ListCustomersHandler {

    private final CustomerDao customers;
    private final CustomerMatches matches;
    private final CurrentActor actor;
    private final AccessPolicy access;

    public ListCustomersHandler(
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
     * @return the page at the offset, or the last page if the offset is past the end, for example after staff paged
     *     on twice before the first answer came
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view customers
     */
    @Transactional(readOnly = true)
    public CustomerPage handle(ListCustomers query) {
        access.require(actor.current(), Permission.CUSTOMER_VIEW);
        int total = customers.count();
        int offset = query.offset() < total ? query.offset() : lastPage(total, query.limit());
        return new CustomerPage(matches.of(customers.findRecentFirst(offset, query.limit())), offset, total);
    }

    private static int lastPage(int total, int limit) {
        return total == 0 ? 0 : (total - 1) / limit * limit;
    }
}

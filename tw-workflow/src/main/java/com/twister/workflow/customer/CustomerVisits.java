package com.twister.workflow.customer;

import com.twister.domain.customer.CustomerId;
import java.util.Collection;
import java.util.Map;

/**
 * How often and when customers came to the workshop. The orders know this, but customer code does not import them, so
 * the order side implements this port.
 */
public interface CustomerVisits {

    /** The visits of each of these customers who has orders; customers without orders may be left out. */
    Map<CustomerId, Visits> forCustomers(Collection<CustomerId> customers);
}

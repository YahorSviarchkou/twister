package com.twister.workflow.customer;

import com.twister.domain.customer.CustomerId;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/** Visits the test records by hand, as the order side would report them. */
public class InMemoryCustomerVisits implements CustomerVisits {

    private final Map<CustomerId, Visits> stored = new HashMap<>();

    public void record(CustomerId customer, Visits visits) {
        stored.put(customer, visits);
    }

    @Override
    public Map<CustomerId, Visits> forCustomers(Collection<CustomerId> customers) {
        return customers.stream().filter(stored::containsKey).collect(Collectors.toMap(id -> id, stored::get));
    }
}

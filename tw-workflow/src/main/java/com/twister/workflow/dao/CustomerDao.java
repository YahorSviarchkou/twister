package com.twister.workflow.dao;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import java.util.List;
import java.util.Optional;

public interface CustomerDao {

    Optional<Customer> findById(CustomerId id);

    /** At most {@code limit} customers matching every field of the filter that is set, by surname and name. */
    List<Customer> find(CustomerFilter filter, int limit);

    /**
     * At most {@code limit} customers after the first {@code offset}, the most recent first: by their last visit (see
     * {@link com.twister.workflow.customer.Visits#last()}), or by their registration while they have none. Ties go to
     * the greater id, compared as text.
     */
    List<Customer> findRecentFirst(int offset, int limit);

    /** How many customers are registered. */
    int count();

    /**
     * Creates or updates the customer with its id and returns it as stored, with the version of this change.
     *
     * @throws com.twister.workflow.shared.StaleDataException if the stored customer has another version than this one
     */
    Customer save(Customer customer);
}

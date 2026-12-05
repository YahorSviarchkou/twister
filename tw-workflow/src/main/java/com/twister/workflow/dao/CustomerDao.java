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

    Customer save(Customer customer);

    void deleteById(CustomerId customerId);
}

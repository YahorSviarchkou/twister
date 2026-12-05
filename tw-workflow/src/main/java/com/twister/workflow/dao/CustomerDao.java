package com.twister.workflow.dao;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.payload.CustomerFilter;
import java.util.List;
import java.util.Optional;

public interface CustomerDao {

    Optional<Customer> findById(CustomerId id);

    /** Customers matching every field of the filter that is set; an empty filter matches all. */
    List<Customer> find(CustomerFilter filter);

    Customer save(Customer customer);

    void deleteById(CustomerId customerId);
}

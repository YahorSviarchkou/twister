package com.twister.workflow.order.support;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.payload.CustomerFilter;
import com.twister.workflow.dao.CustomerDao;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Customers by id; the search is not needed by the scenarios. */
public class InMemoryCustomerDao implements CustomerDao {

    private final Map<CustomerId, Customer> stored = new HashMap<>();

    /** Stores a new customer and returns its id. */
    public CustomerId register(String surname) {
        var customer = new Customer(CustomerId.newId(), surname, "Anna", "Petrovna", "+375291234567", null);
        save(customer);
        return customer.id();
    }

    @Override
    public Optional<Customer> findById(CustomerId id) {
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public List<Customer> find(CustomerFilter filter) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Customer save(Customer customer) {
        stored.put(customer.id(), customer);
        return customer;
    }

    @Override
    public void deleteById(CustomerId customerId) {
        stored.remove(customerId);
    }
}

package com.twister.workflow.service;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.payload.CustomerFilter;
import com.twister.workflow.dao.CustomerDao;
import java.util.List;
import java.util.NoSuchElementException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerService {

    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    private final CustomerDao customerDao;

    public Customer getCustomerById(CustomerId id) {
        return customerDao
                .findById(id)
                .orElseThrow(() -> new NoSuchElementException("Customer not found by id: " + id));
    }

    public List<Customer> findCustomers(CustomerFilter filter) {
        return customerDao.find(filter);
    }

    /** Stores a new customer; the caller gives it a {@linkplain CustomerId#newId() new id}. */
    public void create(Customer customer) {
        if (customer == null) {
            throw new IllegalArgumentException("Customer not exist for creating");
        }

        log.info("Creating customer");
        if (isBlank(customer.name()) || isBlank(customer.surname()) || isBlank(customer.patronymic())) {
            throw new IllegalStateException("Customer name, surname, patronymic must exist");
        }
        // Ids come from the caller, so a stale or copied id must not overwrite another customer.
        if (customerDao.findById(customer.id()).isPresent()) {
            throw new IllegalStateException("Customer[id: %s] already exists".formatted(customer.id()));
        }

        customerDao.save(customer);
        log.info("Customer successfully created with id: {}", customer.id());
    }

    /** Changes the stored customer with the same id; {@code null} values keep what is stored. */
    public void update(Customer changes) {
        if (changes == null) {
            throw new IllegalArgumentException("Customer not exist for updating");
        }

        log.info("Updating customer with id: {}", changes.id());
        Customer stored = getCustomerById(changes.id());

        customerDao.save(new Customer(
                stored.id(),
                orStored(changes.surname(), stored.surname()),
                orStored(changes.name(), stored.name()),
                orStored(changes.patronymic(), stored.patronymic()),
                orStored(changes.phone(), stored.phone()),
                orStored(changes.email(), stored.email())));
        log.info("Customer with id: {}, successfully updated", changes.id());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static <T> T orStored(T value, T stored) {
        return value == null ? stored : value;
    }
}

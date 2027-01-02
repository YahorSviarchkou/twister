package com.twister.workflow.customer;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RegisterCustomerHandler {

    private final CustomerDao customers;
    private final CustomerChanges changes;

    RegisterCustomerHandler(CustomerDao customers, CustomerChanges changes) {
        this.customers = customers;
        this.changes = changes;
    }

    /**
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not manage customers
     * @throws com.twister.domain.shared.DomainException if the details are incomplete or the phone is taken
     */
    public CustomerId handle(RegisterCustomer command) {
        changes.requireManager();
        Customer customer = changes.checked(
                null,
                CustomerId.newId(),
                0,
                command.surname(),
                command.name(),
                command.patronymic(),
                command.phone(),
                command.email());
        customers.save(customer);
        return customer.id();
    }
}

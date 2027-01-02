package com.twister.workflow.customer;

import com.twister.domain.customer.Customer;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class UpdateCustomerHandler {

    private final CustomerDao customers;
    private final CustomerChanges changes;

    UpdateCustomerHandler(CustomerDao customers, CustomerChanges changes) {
        this.customers = customers;
        this.changes = changes;
    }

    /**
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not manage customers
     * @throws NotFoundException if the customer is not registered
     * @throws com.twister.workflow.shared.StaleDataException if the customer has changed since the version given
     * @throws com.twister.domain.shared.DomainException if the details are incomplete or the phone is taken
     */
    public void handle(UpdateCustomer command) {
        changes.requireManager();
        Customer stored =
                customers.findById(command.id()).orElseThrow(() -> new NotFoundException("customer", command.id()));
        customers.save(changes.checked(
                stored,
                command.id(),
                command.version(),
                command.surname(),
                command.name(),
                command.patronymic(),
                command.phone(),
                command.email()));
    }
}

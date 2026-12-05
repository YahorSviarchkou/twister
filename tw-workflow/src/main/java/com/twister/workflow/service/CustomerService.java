package com.twister.workflow.service;

import com.twister.domain.Customer;
import com.twister.domain.vehicle.Vehicle;
import com.twister.payload.CustomerFilter;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.vehicle.VehicleService;
import java.util.NoSuchElementException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomerService {

    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    private final CustomerDao customerDao;

    private final VehicleService vehicleService;

    public Customer getCustomerById(Long id) {
        return customerDao
                .findById(id)
                .orElseThrow(() -> new NoSuchElementException("Customer not found by id: " + id));
    }

    public Page<Customer> getAllCustomers(CustomerFilter filter, Pageable pageable) {
        return customerDao.findAll(filter, pageable);
    }

    public Page<Customer> getAllCustomers(Pageable pageable) {
        return customerDao.findAll(pageable);
    }

    public void create(Customer customer) {
        if (customer == null) {
            throw new IllegalArgumentException("Customer not exist for creating");
        }
        if (customer.getTransportList() != null && !customer.getTransportList().isEmpty()) {
            throw new IllegalStateException("Customer must not contain vehicles on creating");
        }

        log.info("Creating customer");
        if (customer.getName() == null
                || customer.getName().isBlank()
                || customer.getSurname() == null
                || customer.getSurname().isBlank()
                || customer.getPatronymic() == null
                || customer.getPatronymic().isBlank()) {
            throw new IllegalStateException("Customer name, surname, patronymic must exist");
        }

        customer.setId(null);
        Customer dbCustomer = customerDao.save(customer);
        log.info("Customer successfully created with id: {}", dbCustomer.getId());
    }

    public void update(Customer customer) {
        if (customer == null || customer.getId() == null) {
            throw new IllegalArgumentException("Customer not exist for updating");
        }
        if (customer.getTransportList() != null && !customer.getTransportList().isEmpty()) {
            throw new IllegalStateException("Customer must not contain vehicles on updating");
        }

        log.info("Updating customer with id: {}", customer.getId());
        Customer dbCustomer = getCustomerById(customer.getId());

        Optional.ofNullable(customer.getSurname()).ifPresent(dbCustomer::setSurname);
        Optional.ofNullable(customer.getName()).ifPresent(dbCustomer::setName);
        Optional.ofNullable(customer.getPatronymic()).ifPresent(dbCustomer::setPatronymic);
        Optional.ofNullable(customer.getPhone()).ifPresent(dbCustomer::setPhone);

        customerDao.save(dbCustomer);
        log.info("Customer with id: {}, successfully updated", customer.getId());
    }

    // TODO(discuss): linking a vehicle to its owner is a vehicle use case and belongs in the vehicle package, together
    //  with Customer.transportList.
    public void addVehicle(Long customerId, Long vehicleId) {
        if (customerId == null || vehicleId == null) {
            throw new IllegalArgumentException("customerId and vehicleId must exist");
        }

        Customer customer = getCustomerById(customerId);
        Vehicle vehicle = vehicleService.getVehicleById(vehicleId);

        log.info("Adding vehicle[id: {}] to customer[id: {}]", vehicleId, customerId);
        if (customer.getTransportList().contains(vehicle)) {
            throw new IllegalStateException(
                    "Customer[id: %s] already has vehicle[id: %s]".formatted(customerId, vehicleId));
        }

        customer.getTransportList().add(vehicle);
        customerDao.save(customer);
        log.info("Vehicle [id: {}] successfully added to customer[id: {}]", vehicleId, customerId);
    }
}

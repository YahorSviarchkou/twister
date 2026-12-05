package com.twister.workflow.vehicle;

import com.twister.domain.shared.DomainException;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RegisterVehicleHandler {

    private final VehicleDao vehicles;
    private final CustomerDao customers;

    public RegisterVehicleHandler(VehicleDao vehicles, CustomerDao customers) {
        this.vehicles = vehicles;
        this.customers = customers;
    }

    public VehicleId handle(RegisterVehicle command) {
        if (customers.findById(command.owner()).isEmpty()) {
            throw new NotFoundException("customer", command.owner());
        }
        if (command.name() == null || command.name().isBlank()) {
            throw new DomainException("vehicle.name.missing");
        }
        if (vehicles.findByName(command.name()).isPresent()) {
            throw new DomainException("vehicle.name.taken", command.name());
        }
        var vehicle = new Vehicle(
                VehicleId.newId(),
                command.owner(),
                command.name(),
                command.description(),
                command.model(),
                command.issueYear(),
                command.type(),
                command.brand(),
                command.country(),
                command.sku(),
                command.url());
        vehicles.save(vehicle);
        return vehicle.id();
    }
}

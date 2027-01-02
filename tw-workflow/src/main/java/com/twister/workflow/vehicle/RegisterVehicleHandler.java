package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleDetails;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RegisterVehicleHandler {

    private final VehicleDao vehicles;
    private final CustomerDao customers;
    private final VehicleChanges changes;

    public RegisterVehicleHandler(VehicleDao vehicles, CustomerDao customers, VehicleChanges changes) {
        this.vehicles = vehicles;
        this.customers = customers;
        this.changes = changes;
    }

    /**
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not manage customers
     * @throws NotFoundException if the owner, the type or the brand is not stored
     * @throws com.twister.domain.shared.DomainException if the name is missing, a text is too long or the year is impossible
     */
    public VehicleId handle(RegisterVehicle command) {
        changes.requireManager();
        if (customers.findById(command.owner()).isEmpty()) {
            throw new NotFoundException("customer", command.owner());
        }
        var details = new VehicleDetails(
                command.name(),
                command.model(),
                changes.year(command.issueYear()),
                command.serialNumber(),
                command.colour(),
                command.description());
        var vehicle = Vehicle.register(
                command.owner(), details, changes.type(command.typeId()), changes.brand(command.brandId()));
        vehicles.save(vehicle);
        return vehicle.id();
    }
}

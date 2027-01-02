package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleDetails;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ChangeVehicleHandler {

    private final VehicleDao vehicles;
    private final VehicleChanges changes;

    public ChangeVehicleHandler(VehicleDao vehicles, VehicleChanges changes) {
        this.vehicles = vehicles;
        this.changes = changes;
    }

    /**
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not manage customers
     * @throws NotFoundException if the vehicle, the type or the brand is not stored
     * @throws com.twister.workflow.shared.StaleDataException if the vehicle has changed since the version given
     * @throws com.twister.domain.shared.DomainException if the name is missing, a text is too long or the year is
     *     impossible
     */
    public void handle(ChangeVehicle command) {
        changes.requireManager();
        Vehicle stored =
                vehicles.findById(command.id()).orElseThrow(() -> new NotFoundException("vehicle", command.id()));
        var details = new VehicleDetails(
                command.name(),
                command.model(),
                changes.year(command.issueYear()),
                command.serialNumber(),
                command.colour(),
                command.description());
        vehicles.save(stored.change(
                details, changes.type(command.typeId()), changes.brand(command.brandId()), command.version()));
    }
}

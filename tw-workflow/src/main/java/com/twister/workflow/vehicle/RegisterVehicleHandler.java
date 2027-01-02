package com.twister.workflow.vehicle;

import com.twister.domain.access.Permission;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleDetails;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RegisterVehicleHandler {

    private final VehicleDao vehicles;
    private final CustomerDao customers;
    private final ReferenceDao<VehicleType> types;
    private final ReferenceDao<VehicleBrand> brands;
    private final CurrentActor actor;
    private final AccessPolicy access;

    public RegisterVehicleHandler(
            VehicleDao vehicles,
            CustomerDao customers,
            ReferenceDao<VehicleType> types,
            ReferenceDao<VehicleBrand> brands,
            CurrentActor actor,
            AccessPolicy access) {
        this.vehicles = vehicles;
        this.customers = customers;
        this.types = types;
        this.brands = brands;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not manage customers
     * @throws NotFoundException if the owner, the type or the brand is not stored
     * @throws com.twister.domain.shared.DomainException if the name is missing or a text is too long
     */
    public VehicleId handle(RegisterVehicle command) {
        access.require(actor.current(), Permission.CUSTOMER_MANAGE);
        if (customers.findById(command.owner()).isEmpty()) {
            throw new NotFoundException("customer", command.owner());
        }
        var details = new VehicleDetails(
                command.name(),
                command.model(),
                command.issueYear(),
                command.serialNumber(),
                command.colour(),
                command.description());
        var vehicle = Vehicle.register(command.owner(), details, type(command.typeId()), brand(command.brandId()));
        vehicles.save(vehicle);
        return vehicle.id();
    }

    private VehicleType type(Long id) {
        return id == null ? null : types.findById(id).orElseThrow(() -> new NotFoundException("vehicleType", id));
    }

    private VehicleBrand brand(Long id) {
        return id == null ? null : brands.findById(id).orElseThrow(() -> new NotFoundException("vehicleBrand", id));
    }
}

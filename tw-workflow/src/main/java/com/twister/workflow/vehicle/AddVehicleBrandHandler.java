package com.twister.workflow.vehicle;

import com.twister.domain.access.Permission;
import com.twister.domain.shared.DomainException;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.Names;
import com.twister.workflow.shared.UseCase;

/**
 * Adds a brand with {@link Permission#CUSTOMER_MANAGE}: whoever registers a vehicle may add the brand the list lacks.
 */
@UseCase
public class AddVehicleBrandHandler {

    private final ReferenceDao<VehicleBrand> brands;
    private final CurrentActor actor;
    private final AccessPolicy access;

    public AddVehicleBrandHandler(ReferenceDao<VehicleBrand> brands, CurrentActor actor, AccessPolicy access) {
        this.brands = brands;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @return the new brand
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not manage customers
     * @throws DomainException if the name is missing or taken
     */
    public VehicleBrandChoice handle(AddVehicleBrand command) {
        access.require(actor.current(), Permission.CUSTOMER_MANAGE);
        String name = Names.clean(command.name());
        if (name == null) {
            throw new DomainException("vehicleBrand.name.missing");
        }
        if (Names.taken(brands.findAll(), VehicleBrand::getId, VehicleBrand::getName, name, null)) {
            throw new DomainException("vehicleBrand.name.taken", name);
        }
        var brand = new VehicleBrand();
        brand.setName(name);
        return VehicleBrandChoice.of(brands.save(brand));
    }
}

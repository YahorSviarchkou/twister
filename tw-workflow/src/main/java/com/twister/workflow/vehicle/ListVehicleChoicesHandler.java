package com.twister.workflow.vehicle;

import com.twister.domain.access.Permission;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.util.Comparator;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lists what a vehicle form offers. It needs {@link Permission#CUSTOMER_VIEW}, like the rest of the customers' vehicles;
 * every role has it.
 */
@UseCase
public class ListVehicleChoicesHandler {

    private final ReferenceDao<VehicleType> types;
    private final ReferenceDao<VehicleBrand> brands;
    private final CurrentActor actor;
    private final AccessPolicy access;

    public ListVehicleChoicesHandler(
            ReferenceDao<VehicleType> types,
            ReferenceDao<VehicleBrand> brands,
            CurrentActor actor,
            AccessPolicy access) {
        this.types = types;
        this.brands = brands;
        this.actor = actor;
        this.access = access;
    }

    /** @throws com.twister.workflow.access.AccessDeniedException if the current user may not view customers */
    @Transactional(readOnly = true)
    public VehicleChoices handle(ListVehicleChoices query) {
        access.require(actor.current(), Permission.CUSTOMER_VIEW);
        return new VehicleChoices(
                types.findAll().stream()
                        .sorted(Comparator.comparing(VehicleType::getId))
                        .map(VehicleTypeChoice::of)
                        .toList(),
                brands.findAll().stream().map(VehicleBrandChoice::of).toList());
    }
}

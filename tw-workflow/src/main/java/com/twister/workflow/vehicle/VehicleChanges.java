package com.twister.workflow.vehicle;

import com.twister.domain.access.Permission;
import com.twister.domain.shared.DomainException;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.NotFoundException;
import java.time.Clock;
import java.time.Year;
import org.springframework.stereotype.Component;

/**
 * The steps registering and changing a vehicle share: only someone with {@link Permission#CUSTOMER_MANAGE} may do it,
 * and the year, the type and the brand are checked the same way.
 */
@Component
public class VehicleChanges {

    // Older vehicles are restored, not repaired: a year before this is a typo.
    private static final int FIRST_YEAR = 1900;

    private final ReferenceDao<VehicleType> types;
    private final ReferenceDao<VehicleBrand> brands;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public VehicleChanges(
            ReferenceDao<VehicleType> types,
            ReferenceDao<VehicleBrand> brands,
            CurrentActor actor,
            AccessPolicy access,
            Clock clock) {
        this.types = types;
        this.brands = brands;
        this.actor = actor;
        this.access = access;
        this.clock = clock;
    }

    void requireManager() {
        access.require(actor.current(), Permission.CUSTOMER_MANAGE);
    }

    /**
     * The year, or {@code null} if not given. Next year's models are sold in autumn.
     *
     * @throws DomainException {@code vehicle.year.invalid} before 1900 or after next year
     */
    Integer year(Integer year) {
        if (year != null && (year < FIRST_YEAR || year > Year.now(clock).getValue() + 1)) {
            throw new DomainException("vehicle.year.invalid", year);
        }
        return year;
    }

    VehicleType type(Long id) {
        return id == null ? null : types.findById(id).orElseThrow(() -> new NotFoundException("vehicleType", id));
    }

    VehicleBrand brand(Long id) {
        return id == null ? null : brands.findById(id).orElseThrow(() -> new NotFoundException("vehicleBrand", id));
    }
}

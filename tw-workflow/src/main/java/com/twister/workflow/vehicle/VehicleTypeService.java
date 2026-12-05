package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.service.reference.ReferenceService;
import org.springframework.stereotype.Service;

/** Vehicle types (bike, kick scooter, e-scooter) as reference data: a new type is a record, not code. */
@Service
public class VehicleTypeService extends ReferenceService<VehicleType> {

    @Override
    protected Class<VehicleType> getReferenceClass() {
        return VehicleType.class;
    }
}

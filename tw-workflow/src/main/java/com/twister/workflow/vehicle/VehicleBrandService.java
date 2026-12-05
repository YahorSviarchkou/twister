package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleBrand;
import com.twister.workflow.service.reference.ReferenceService;
import org.springframework.stereotype.Service;

@Service
public class VehicleBrandService extends ReferenceService<VehicleBrand> {

    @Override
    protected Class<VehicleBrand> getReferenceClass() {
        return VehicleBrand.class;
    }
}

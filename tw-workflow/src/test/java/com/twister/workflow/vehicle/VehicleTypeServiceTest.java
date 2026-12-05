package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.unit.reference.BaseReferenceServiceTest;

class VehicleTypeServiceTest extends BaseReferenceServiceTest<VehicleType, VehicleTypeService> {

    @Override
    protected VehicleTypeService createService() {
        return new VehicleTypeService();
    }

    @Override
    protected VehicleType createDomain(Long id, String name) {
        var reference = new VehicleType();
        reference.setId(id);
        reference.setName(name);
        return reference;
    }
}

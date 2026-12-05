package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleBrand;
import com.twister.workflow.unit.reference.BaseReferenceServiceTest;

class VehicleBrandServiceTest extends BaseReferenceServiceTest<VehicleBrand, VehicleBrandService> {

    @Override
    protected VehicleBrandService createService() {
        return new VehicleBrandService();
    }

    @Override
    protected VehicleBrand createDomain(Long id, String name) {
        var reference = new VehicleBrand();
        reference.setId(id);
        reference.setName(name);
        return reference;
    }
}

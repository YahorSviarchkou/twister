package com.twister.workflow.vehicle;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleType;

class InMemoryVehicleDaoTest extends VehicleDaoContract {

    @Override
    protected VehicleDao vehicles() {
        return new InMemoryVehicleDao();
    }

    @Override
    protected CustomerId owner() {
        return CustomerId.newId();
    }

    @Override
    protected VehicleType type() {
        var type = new VehicleType();
        type.setId(1L);
        type.setName("BIKE");
        return type;
    }
}

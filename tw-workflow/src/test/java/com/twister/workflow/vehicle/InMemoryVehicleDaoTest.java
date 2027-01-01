package com.twister.workflow.vehicle;

import com.twister.domain.customer.CustomerId;

class InMemoryVehicleDaoTest extends VehicleDaoContract {

    @Override
    protected VehicleDao vehicles() {
        return new InMemoryVehicleDao();
    }

    @Override
    protected CustomerId owner() {
        return CustomerId.newId();
    }
}

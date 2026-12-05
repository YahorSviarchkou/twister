package com.twister.workflow.vehicle;

import com.twister.domain.order.SubjectId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.order.OrderSubjects;
import org.springframework.stereotype.Component;

/** In this vertical orders are opened for vehicles: a subject id is a vehicle id (see tw-docs/adr/0005). */
@Component
public class VehicleSubjects implements OrderSubjects {

    private final VehicleDao vehicles;

    public VehicleSubjects(VehicleDao vehicles) {
        this.vehicles = vehicles;
    }

    @Override
    public boolean exists(SubjectId id) {
        return vehicles.findById(VehicleId.of(id)).isPresent();
    }
}

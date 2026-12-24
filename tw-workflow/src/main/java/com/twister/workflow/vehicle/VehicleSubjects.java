package com.twister.workflow.vehicle;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.SubjectId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.order.OrderSubjects;
import com.twister.workflow.order.SubjectNames;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * In this vertical orders are opened for vehicles: a subject id is a vehicle id, and a subject is named by the
 * vehicle's name (see tw-docs/adr/0005).
 */
@Component
public class VehicleSubjects implements OrderSubjects, SubjectNames {

    private final VehicleDao vehicles;

    public VehicleSubjects(VehicleDao vehicles) {
        this.vehicles = vehicles;
    }

    @Override
    public boolean exists(SubjectId id) {
        return vehicles.findById(VehicleId.of(id)).isPresent();
    }

    @Override
    public boolean belongsTo(SubjectId id, CustomerId customer) {
        return vehicles.findById(VehicleId.of(id))
                .filter(vehicle -> vehicle.owner().equals(customer))
                .isPresent();
    }

    // One lookup per subject: a board page is short, and the vehicles are on the same PC.
    @Override
    public Map<SubjectId, String> namesOf(Collection<SubjectId> subjects) {
        Map<SubjectId, String> names = new HashMap<>();
        for (SubjectId subject : subjects) {
            vehicles.findById(VehicleId.of(subject)).ifPresent(vehicle -> names.put(subject, vehicle.name()));
        }
        return names;
    }
}

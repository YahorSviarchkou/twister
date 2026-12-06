package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.dao.reference.InMemoryReferenceDao;

/** The vehicle types as the migrations seed them: bike, kick scooter and e-scooter, numbered 1 to 3 by their codes. */
public class InMemoryVehicleTypes extends InMemoryReferenceDao<VehicleType> {

    public static final long BIKE = 1;
    public static final long KICK_SCOOTER = 2;
    public static final long E_SCOOTER = 3;

    public InMemoryVehicleTypes() {
        for (String code : new String[] {"BIKE", "KICK_SCOOTER", "E_SCOOTER"}) {
            var type = new VehicleType();
            type.setName(code);
            save(type);
        }
    }
}

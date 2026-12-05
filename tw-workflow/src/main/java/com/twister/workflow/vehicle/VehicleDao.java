package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import java.util.List;
import java.util.Optional;

/** Storage of vehicles: the bikes, kick scooters and e-scooters the workshop knows. */
public interface VehicleDao {

    /** The vehicle with this id, if it exists. */
    Optional<Vehicle> findById(Long id);

    /** The vehicle with exactly this name, if it exists. */
    Optional<Vehicle> findByName(String name);

    /** Vehicles matching every field of the filter that is set; an empty filter matches all. */
    List<Vehicle> find(VehicleFilter filter);

    /** Creates or updates the vehicle and returns it as stored, with its id. */
    Vehicle save(Vehicle vehicle);
}

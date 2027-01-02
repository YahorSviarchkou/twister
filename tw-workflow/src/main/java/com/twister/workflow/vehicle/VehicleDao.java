package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import java.util.List;
import java.util.Optional;

/** Storage of vehicles: the bikes, kick scooters and e-scooters of the workshop's customers. */
public interface VehicleDao {

    /** The vehicle with this id, if it exists. */
    Optional<Vehicle> findById(VehicleId id);

    /** Vehicles matching every field of the filter that is set, sorted by name and then by id; an empty filter matches all. */
    List<Vehicle> find(VehicleFilter filter);

    /**
     * Creates or updates the vehicle with its id and returns it as stored, with the version of this change.
     *
     * @throws com.twister.workflow.shared.StaleDataException if the stored vehicle has another version than this one
     */
    Vehicle save(Vehicle vehicle);
}

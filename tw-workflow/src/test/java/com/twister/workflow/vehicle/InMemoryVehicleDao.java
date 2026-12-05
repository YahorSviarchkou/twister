package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Vehicles by id; the filter matches only by owner, which is all the scenarios ask for. */
public class InMemoryVehicleDao implements VehicleDao {

    private final Map<VehicleId, Vehicle> stored = new HashMap<>();

    @Override
    public Optional<Vehicle> findById(VehicleId id) {
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public Optional<Vehicle> findByName(String name) {
        return stored.values().stream()
                .filter(vehicle -> Objects.equals(vehicle.name(), name))
                .findFirst();
    }

    @Override
    public List<Vehicle> find(VehicleFilter filter) {
        return stored.values().stream()
                .filter(vehicle -> filter.owner() == null || filter.owner().equals(vehicle.owner()))
                .toList();
    }

    @Override
    public Vehicle save(Vehicle vehicle) {
        stored.put(vehicle.id(), vehicle);
        return vehicle;
    }

    public int count() {
        return stored.size();
    }
}

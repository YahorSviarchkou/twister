package com.twister.workflow.vehicle;

import com.twister.domain.reference.Reference;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.dao.reference.Stored;
import com.twister.workflow.shared.TextFolding;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Vehicles by id, filtered and sorted by name like the SQLite adapter does. Unlike there, an owner, a type, a brand or
 * a country that is stored nowhere is accepted: the use cases look them up first.
 */
public class InMemoryVehicleDao implements VehicleDao {

    private final Map<VehicleId, Vehicle> stored = new HashMap<>();

    @Override
    public Optional<Vehicle> findById(VehicleId id) {
        return Optional.ofNullable(stored.get(id)).map(InMemoryVehicleDao::copy);
    }

    @Override
    public Optional<Vehicle> findByName(String name) {
        return stored.values().stream()
                .filter(vehicle -> Objects.equals(vehicle.name(), name))
                .findFirst()
                .map(InMemoryVehicleDao::copy);
    }

    @Override
    public List<Vehicle> find(VehicleFilter filter) {
        return stored.values().stream()
                .filter(vehicle -> contains(vehicle.name(), filter.name()))
                .filter(vehicle -> contains(vehicle.model(), filter.model()))
                .filter(vehicle -> hasId(vehicle.brand(), filter.brandId()))
                .filter(vehicle -> hasId(vehicle.type(), filter.vehicleTypeId()))
                .filter(vehicle -> hasId(vehicle.country(), filter.countryId()))
                .filter(vehicle ->
                        filter.issueYear() == null || filter.issueYear().equals(vehicle.issueYear()))
                .filter(vehicle -> filter.owner() == null || filter.owner().equals(vehicle.owner()))
                .sorted(Comparator.comparing(Vehicle::name))
                .map(InMemoryVehicleDao::copy)
                .toList();
    }

    @Override
    public Vehicle save(Vehicle vehicle) {
        if (findByName(vehicle.name())
                .filter(other -> !other.id().equals(vehicle.id()))
                .isPresent()) {
            throw new IllegalStateException("UNIQUE constraint failed: " + vehicle.name());
        }
        stored.put(vehicle.id(), copy(vehicle));
        return vehicle;
    }

    // The type, the brand and the country can be changed in place; such a change must not reach the store.
    private static Vehicle copy(Vehicle vehicle) {
        return new Vehicle(
                vehicle.id(),
                vehicle.owner(),
                vehicle.name(),
                vehicle.description(),
                vehicle.model(),
                vehicle.issueYear(),
                copy(vehicle.type()),
                copy(vehicle.brand()),
                copy(vehicle.country()),
                vehicle.sku(),
                vehicle.url());
    }

    private static <T extends Reference> T copy(T reference) {
        return reference == null ? null : Stored.copy(reference);
    }

    private static boolean contains(String text, String part) {
        return part == null || (text != null && TextFolding.fold(text).contains(TextFolding.fold(part)));
    }

    private static boolean hasId(Reference reference, Long id) {
        return id == null || (reference != null && id.equals(reference.getId()));
    }

    public int count() {
        return stored.size();
    }
}

package com.twister.workflow.vehicle;

import com.twister.domain.reference.Reference;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.dao.reference.Stored;
import com.twister.workflow.shared.SerialNumbers;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.shared.TextFolding;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Vehicles by id, filtered and sorted by name like the SQLite adapter does. Unlike there, an owner, a type or a brand
 * that is stored nowhere is accepted: the use cases look them up first.
 */
public class InMemoryVehicleDao implements VehicleDao {

    private final Map<VehicleId, Vehicle> stored = new HashMap<>();

    @Override
    public Optional<Vehicle> findById(VehicleId id) {
        return Optional.ofNullable(stored.get(id)).map(InMemoryVehicleDao::copy);
    }

    @Override
    public List<Vehicle> find(VehicleFilter filter) {
        return stored.values().stream()
                .filter(vehicle -> contains(vehicle.name(), filter.name()))
                .filter(vehicle -> contains(vehicle.model(), filter.model()))
                .filter(vehicle -> hasId(vehicle.brand(), filter.brandId()))
                .filter(vehicle -> hasId(vehicle.type(), filter.vehicleTypeId()))
                .filter(vehicle -> hasSerialNumber(vehicle, filter.serialNumber()))
                .filter(vehicle ->
                        filter.issueYear() == null || filter.issueYear().equals(vehicle.issueYear()))
                .filter(vehicle -> filter.owner() == null || filter.owner().equals(vehicle.owner()))
                .sorted(Comparator.comparing(Vehicle::name)
                        .thenComparing(vehicle -> vehicle.id().value().toString()))
                .map(InMemoryVehicleDao::copy)
                .toList();
    }

    @Override
    public Vehicle save(Vehicle vehicle) {
        Vehicle before = stored.get(vehicle.id());
        if (vehicle.version() != (before == null ? 0 : before.version())) {
            throw new StaleDataException("vehicle", vehicle.id());
        }
        // Like the SQLite adapter, only a real change counts.
        boolean changed = before != null && !before.equals(vehicle);
        Vehicle saved = copy(vehicle, changed ? vehicle.version() + 1 : vehicle.version());
        stored.put(saved.id(), saved);
        return copy(saved);
    }

    // The type and the brand can be changed in place; such a change must not reach the store.
    private static Vehicle copy(Vehicle vehicle) {
        return copy(vehicle, vehicle.version());
    }

    private static Vehicle copy(Vehicle vehicle, long version) {
        return new Vehicle(
                vehicle.id(),
                vehicle.owner(),
                vehicle.name(),
                vehicle.description(),
                vehicle.model(),
                vehicle.issueYear(),
                copy(vehicle.type()),
                copy(vehicle.brand()),
                vehicle.serialNumber(),
                vehicle.colour(),
                version);
    }

    private static <T extends Reference> T copy(T reference) {
        return reference == null ? null : Stored.copy(reference);
    }

    private static boolean contains(String text, String part) {
        return part == null || (text != null && TextFolding.fold(text).contains(TextFolding.fold(part)));
    }

    private static boolean hasSerialNumber(Vehicle vehicle, String part) {
        return contains(SerialNumbers.key(vehicle.serialNumber()), SerialNumbers.key(part));
    }

    private static boolean hasId(Reference reference, Long id) {
        return id == null || (reference != null && id.equals(reference.getId()));
    }

    public int count() {
        return stored.size();
    }
}

package com.twister.workflow.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.shared.StaleDataException;
import org.junit.jupiter.api.Test;

/**
 * The {@link VehicleDao} contract. Every implementation extends this class, so the in-memory fake the scenarios run on
 * and the storage adapter behave the same.
 */
public abstract class VehicleDaoContract {

    /** A new, empty store for each test. */
    protected abstract VehicleDao vehicles();

    /** A customer the store accepts as an owner, another one each time. */
    protected abstract CustomerId owner();

    /** A vehicle type the store knows. */
    protected abstract VehicleType type();

    @Test
    void aSavedVehicleIsFoundById() {
        VehicleDao vehicles = vehicles();
        Vehicle bike = vehicle(owner(), "Anna's bike", "Urban-X", 2022);

        vehicles.save(bike);

        assertThat(vehicles.findById(bike.id())).contains(bike);
        assertThat(vehicles.findById(VehicleId.newId())).isEmpty();
    }

    @Test
    void findsByEveryFieldOfTheFilterSortedByName() {
        VehicleDao vehicles = vehicles();
        CustomerId anna = owner();
        Vehicle scooter = vehicles.save(vehicle(anna, "Scooter", "Kick-1", 2024));
        Vehicle bike = vehicles.save(vehicle(anna, "Bike", "Urban-X", 2022));
        Vehicle other = vehicles.save(vehicle(owner(), "City bike", "Urban-Y", 2022));

        assertThat(vehicles.find(filter(null, null, null, null))).containsExactly(bike, other, scooter);
        assertThat(vehicles.find(filter(null, null, null, anna))).containsExactly(bike, scooter);
        assertThat(vehicles.find(filter("BIKE", null, null, null))).containsExactly(bike, other);
        assertThat(vehicles.find(filter(null, "urban", 2022, anna))).containsExactly(bike);
    }

    @Test
    void aCopyReadBeforeTheLastChangeIsRefused() {
        VehicleDao vehicles = vehicles();
        Vehicle first = vehicles.save(vehicle(owner(), "First", null, null));
        Vehicle changed = vehicles.save(new Vehicle(
                first.id(), first.owner(), "Second", null, null, null, null, null, null, null, first.version()));

        assertThat(changed.version()).isEqualTo(first.version() + 1);
        assertThat(vehicles.findById(first.id())).contains(changed);
        assertThat(vehicles.save(changed)).as("nothing new to store").isEqualTo(changed);
        assertThatThrownBy(() -> vehicles.save(new Vehicle(
                        first.id(), first.owner(), "Third", null, null, null, null, null, null, null, first.version())))
                .isInstanceOf(StaleDataException.class)
                .satisfies(
                        e -> assertThat(((StaleDataException) e).messageKey()).isEqualTo("vehicle.stale"));
        assertThat(vehicles.findById(first.id())).contains(changed);
    }

    @Test
    void namesMayRepeatAndAChangeTouchesOnlyItsVehicle() {
        VehicleDao vehicles = vehicles();
        CustomerId anna = owner();
        Vehicle bike = vehicles.save(vehicle(anna, "Bike", "Urban-X", 2022));

        Vehicle same = vehicles.save(vehicle(anna, "Bike", "Urban-X", 2022));
        Vehicle others = vehicles.save(vehicle(owner(), "Bike", "Urban-Y", 2023));
        vehicles.save(new Vehicle(bike.id(), anna, "Bike", "Red", "Urban-X", 2022, null, null, null, null, 0));

        assertThat(vehicles.find(filter("Bike", null, null, null))).hasSize(3);
        assertThat(vehicles.findById(bike.id())).map(Vehicle::description).contains("Red");
        assertThat(vehicles.findById(same.id())).contains(same);
        assertThat(vehicles.findById(others.id())).contains(others);
    }

    @Test
    void findsByAPartOfTheSerialNumberWithoutSpacesHyphensAndCase() {
        VehicleDao vehicles = vehicles();
        Vehicle bike = vehicles.save(numbered("WTU-123 456 A"));
        Vehicle scooter = vehicles.save(numbered("sn123456"));
        vehicles.save(numbered("WTU 999"));
        vehicles.save(numbered(null));

        assertThat(vehicles.find(VehicleFilter.withSerialNumber("wtu1234"))).containsExactly(bike);
        assertThat(vehicles.find(VehicleFilter.withSerialNumber("123-456"))).containsExactlyInAnyOrder(bike, scooter);
        assertThat(vehicles.find(VehicleFilter.withSerialNumber("%"))).isEmpty();
        assertThat(vehicles.findById(bike.id())).map(Vehicle::serialNumber).contains("WTU-123 456 A");
    }

    private Vehicle numbered(String serialNumber) {
        return new Vehicle(VehicleId.newId(), owner(), "Bike", null, null, null, null, null, serialNumber, "Blue", 0);
    }

    @Test
    void findsByTypeAndKeepsItWhenTheReadOneIsChanged() {
        VehicleDao vehicles = vehicles();
        VehicleType type = type();
        var bike = new Vehicle(VehicleId.newId(), owner(), "Bike", null, null, null, type, null, null, null, 0);
        vehicles.save(bike);
        vehicles.save(vehicle(owner(), "Other", null, null));

        vehicles.findById(bike.id()).orElseThrow().type().setName("CHANGED");

        assertThat(vehicles.find(new VehicleFilter(null, null, null, type.getId(), null, null, null)))
                .singleElement()
                .satisfies(found -> assertThat(found.type().getName()).isEqualTo(type.getName()));
    }

    private static VehicleFilter filter(String name, String model, Integer year, CustomerId owner) {
        return new VehicleFilter(name, model, null, null, year, null, owner);
    }

    private static Vehicle vehicle(CustomerId owner, String name, String model, Integer year) {
        return new Vehicle(VehicleId.newId(), owner, name, null, model, year, null, null, null, null, 0);
    }
}

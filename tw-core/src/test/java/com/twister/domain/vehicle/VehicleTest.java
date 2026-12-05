package com.twister.domain.vehicle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Reference;
import com.twister.domain.reference.SpareBrand;
import org.junit.jupiter.api.Test;

class VehicleTest {

    @Test
    void referencesOfDifferentKindsAreNeverEqual() {
        assertNotEquals(named(new VehicleType()), named(new VehicleBrand()));
        assertNotEquals(named(new VehicleBrand()), named(new VehicleType()));
        assertNotEquals(named(new VehicleBrand()), named(new SpareBrand()));
    }

    @Test
    void referencesOfTheSameKindCompareByFields() {
        assertEquals(named(new VehicleType()), named(new VehicleType()));
        assertEquals(named(new VehicleBrand()), named(new VehicleBrand()));
    }

    @Test
    void orderRefersToTheVehicleByTheSameValue() {
        VehicleId id = VehicleId.newId();

        assertEquals(id.value(), id.asSubject().value());
        assertEquals(id, VehicleId.of(id.asSubject()));
    }

    @Test
    void vehicleHasAnIdAndAnOwner() {
        assertThrows(NullPointerException.class, () -> vehicle(VehicleId.newId(), null));
        assertThrows(NullPointerException.class, () -> vehicle(null, CustomerId.newId()));
    }

    private static Vehicle vehicle(VehicleId id, CustomerId owner) {
        return new Vehicle(id, owner, "City bike", null, null, null, null, null, null, null, null);
    }

    private static <R extends Reference> R named(R reference) {
        reference.setName("Bike");
        return reference;
    }
}

package com.twister.domain.vehicle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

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
    void vehiclesCompareByFields() {
        Vehicle bike = new Vehicle();
        bike.setModel("Rockhopper");
        bike.setType(named(new VehicleType()));
        Vehicle same = new Vehicle();
        same.setModel("Rockhopper");
        same.setType(named(new VehicleType()));

        assertEquals(bike, same);
        assertNotEquals(bike, new Vehicle());
    }

    private static <R extends Reference> R named(R reference) {
        reference.setName("Bike");
        return reference;
    }
}

package com.twister.domain.vehicle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

class VehicleDetailsTest {

    @Test
    void textsAreStrippedAndBlankOnesAreNotGiven() {
        var details = new VehicleDetails(" Blue Merida ", " ", 2021, " WTU 123-A ", "", null);

        assertEquals(new VehicleDetails("Blue Merida", null, 2021, "WTU 123-A", null, null), details);
        assertNull(details.colour());
    }

    @Test
    void unusualDashesAndSpacesOfASerialNumberBecomePlain() {
        var details = new VehicleDetails("Bike", null, null, "WTU\u2011123\u00A0\u00A0456\u2013A", null, null);

        assertEquals("WTU-123 456-A", details.serialNumber());
    }

    @Test
    void nameIsRequired() {
        assertRefused("vehicle.name.missing", () -> new VehicleDetails(" ", null, null, null, null, null));
        assertRefused("vehicle.name.missing", () -> new VehicleDetails(null, null, null, null, null, null));
    }

    @Test
    void eachTextHasItsLimitCountedInCharacters() {
        // An emoji is two chars of a String, but one character.
        new VehicleDetails("🚲".repeat(120), "m".repeat(120), null, "s".repeat(60), "ж".repeat(60), "d".repeat(500));

        assertRefused("vehicle.name.tooLong", () -> new VehicleDetails("n".repeat(121), null, null, null, null, null));
        assertRefused(
                "vehicle.model.tooLong", () -> new VehicleDetails("Bike", "m".repeat(121), null, null, null, null));
        assertRefused(
                "vehicle.serialNumber.tooLong",
                () -> new VehicleDetails("Bike", null, null, "s".repeat(61), null, null));
        assertRefused(
                "vehicle.colour.tooLong", () -> new VehicleDetails("Bike", null, null, null, "ж".repeat(61), null));
        assertRefused(
                "vehicle.description.tooLong",
                () -> new VehicleDetails("Bike", null, null, null, null, "d".repeat(501)));
    }

    @Test
    void aVehicleStoredBeforeTheLimitsStillOpens() {
        var stored = new Vehicle(
                VehicleId.newId(), CustomerId.newId(), "n".repeat(300), null, null, null, null, null, null, null, 0);

        assertEquals(300, stored.name().length());
    }

    private static void assertRefused(String key, Runnable action) {
        assertEquals(key, assertThrows(DomainException.class, action::run).messageKey());
    }
}

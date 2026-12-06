package com.twister.workflow.vehicle;

import com.twister.domain.vehicle.VehicleType;

/**
 * A vehicle type to pick, by its stable code: the stored name, such as {@code BIKE}. Screens show it through
 * {@link #nameKey()}.
 */
public record VehicleTypeChoice(long id, String code) {

    private static final String KEY_PREFIX = "vehicle.type.";

    /** The message key of the display name; a type that has none is shown by its code. */
    public String nameKey() {
        return nameKey(code);
    }

    /** The message key of the display name of the type with this code. */
    public static String nameKey(String code) {
        return KEY_PREFIX + code;
    }

    static VehicleTypeChoice of(VehicleType type) {
        return new VehicleTypeChoice(type.getId(), type.getName());
    }
}

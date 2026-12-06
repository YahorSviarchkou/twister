package com.twister.desktop.vehicle;

import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import javafx.util.StringConverter;
import org.springframework.context.NoSuchMessageException;

/**
 * Vehicle types in the selected language: the bundle's name for a code it knows, such as the seeded ones, and the code
 * itself for a type added without a name in the bundles.
 */
public final class VehicleTypeNames {

    private VehicleTypeNames() {}

    /** The display name of the type with this code, {@code null} for no type. */
    public static String of(String code, FxMessages messages) {
        if (code == null) {
            return null;
        }
        try {
            return messages.get(VehicleTypeChoice.nameKey(code));
        } catch (NoSuchMessageException e) {
            return code;
        }
    }

    /** Shows the types of a combo box by their display names. */
    public static StringConverter<VehicleTypeChoice> converter(FxMessages messages) {
        return new StringConverter<>() {
            @Override
            public String toString(VehicleTypeChoice type) {
                return type == null ? "" : of(type.code(), messages);
            }

            @Override
            public VehicleTypeChoice fromString(String text) {
                throw new UnsupportedOperationException("not editable");
            }
        };
    }
}

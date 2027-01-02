package com.twister.desktop.vehicle;

import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.shared.TextFolding;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;

/**
 * Tells while a name is typed that the customer already has a vehicle of this name. It is only a warning: two bikes of
 * one family may share a name, but more often the desk is about to register the same vehicle twice.
 */
public final class RepeatedName {

    private RepeatedName() {}

    public static BooleanBinding of(ObservableValue<String> name, ObservableList<OwnedVehicle> vehicles) {
        return Bindings.createBooleanBinding(() -> repeats(name.getValue(), vehicles), name, vehicles);
    }

    private static boolean repeats(String name, ObservableList<OwnedVehicle> vehicles) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String typed = TextFolding.fold(name.strip());
        return vehicles.stream().anyMatch(vehicle -> typed.equals(TextFolding.fold(vehicle.name())));
    }
}

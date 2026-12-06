package com.twister.desktop.vehicle;

import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import javafx.scene.control.ComboBox;

/** Binds the type and brand boxes of a vehicle form to its {@link TypeAndBrand}. */
public final class TypeAndBrandFields {

    private TypeAndBrandFields() {}

    /**
     * @param type a box that only picks, showing the types by their display names
     * @param brand an editable box, so a brand the list lacks can be typed
     */
    public static void bind(
            ComboBox<VehicleTypeChoice> type, ComboBox<String> brand, TypeAndBrand model, FxMessages messages) {
        type.setItems(model.types());
        type.setConverter(VehicleTypeNames.converter(messages));
        type.valueProperty().bindBidirectional(model.typeProperty());
        brand.setItems(model.brandNames());
        // Typed text reaches the model at once, not only when the box commits it. The value is bound too: an editable
        // box with no value clears its text whenever its items change, and the choices arrive after the form opens.
        brand.valueProperty().bindBidirectional(model.brandNameProperty());
        brand.getEditor().textProperty().bindBidirectional(model.brandNameProperty());
    }
}

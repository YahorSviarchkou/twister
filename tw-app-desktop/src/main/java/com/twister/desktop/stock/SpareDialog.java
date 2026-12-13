package com.twister.desktop.stock;

import com.twister.desktop.shared.MessageLabels;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.stock.SpareRow;
import javafx.beans.property.StringProperty;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window to add or change a spare; see {@link SpareDialogViewModel}. */
@FxView
@RequiredArgsConstructor
public class SpareDialog {

    private final SpareDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private TextField name;

    @FXML
    private ComboBox<String> type;

    @FXML
    private ComboBox<String> brand;

    @FXML
    private TextField description;

    @FXML
    private TextField price;

    @FXML
    private TextField quantity;

    @FXML
    private Label error;

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        pickOrType(type, model.typeNames(), model.typeNameProperty());
        pickOrType(brand, model.brandNames(), model.brandNameProperty());
        description.textProperty().bindBidirectional(model.descriptionProperty());
        price.textProperty().bindBidirectional(model.priceProperty());
        quantity.textProperty().bindBidirectional(model.quantityProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
        model.load();
    }

    public void edit(SpareRow spare) {
        model.edit(spare);
    }

    /** Whether the spare was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
    }

    /** The id of the stored spare, {@code null} unless it was {@linkplain #saved() saved}. */
    public Long stored() {
        return model.stored();
    }

    @FXML
    void save() {
        model.save();
    }

    @FXML
    void close() {
        root.getScene().getWindow().hide();
    }

    // Typed text reaches the model at once, not only when the box commits it. The value is bound too: an editable
    // box with no value clears its text whenever its items change, and the choices arrive after the form is filled.
    private static void pickOrType(ComboBox<String> box, ObservableList<String> names, StringProperty chosen) {
        box.setItems(names);
        box.valueProperty().bindBidirectional(chosen);
        box.getEditor().textProperty().bindBidirectional(chosen);
    }
}

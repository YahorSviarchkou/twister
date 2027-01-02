package com.twister.desktop.stock;

import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.NumberField;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.stock.SpareRow;
import javafx.beans.property.StringProperty;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window to add or change a spare; see {@link SpareDialogViewModel}. */
@FxView
@RequiredArgsConstructor
public class SpareDialog implements SuspendableDialog {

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
    private NumberField price;

    @FXML
    private NumberField quantity;

    @FXML
    private Label error;

    @FXML
    private Label nameLabel;

    @FXML
    private Label typeLabel;

    @FXML
    private Label brandLabel;

    @FXML
    private Label descriptionLabel;

    @FXML
    private Label priceLabel;

    @FXML
    private Label quantityLabel;

    @FXML
    private Label stillNeeded;

    @FXML
    private Button submit;

    @FXML
    private Button cancel;

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        pickOrType(type, model.typeNames(), model.typeNameProperty());
        pickOrType(brand, model.brandNames(), model.brandNameProperty());
        description.textProperty().bindBidirectional(model.descriptionProperty());
        price.textProperty().bindBidirectional(model.priceProperty());
        quantity.textProperty().bindBidirectional(model.quantityProperty());
        price.reportTo(model.errorKeyProperty(), "money.severalValues");
        quantity.reportTo(model.errorKeyProperty(), "quantity.severalValues");
        var fields = new FormFields(messages, error, model.errorKeyProperty(), this::errorField);
        fields.field(nameLabel, name);
        fields.field(typeLabel, type, model.typeNameProperty());
        fields.field(brandLabel, brand, model.brandNameProperty());
        fields.field(descriptionLabel, description);
        fields.field(priceLabel, price);
        fields.field(quantityLabel, quantity);
        fields.required(nameLabel);
        fields.required(priceLabel);
        fields.required(quantityLabel);
        fields.submit(submit, stillNeeded, model.missingFieldsProperty(), model.busyProperty());
        cancel.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        price.setPromptText(messages.get("form.example", MoneyFormat.format(new Money(125_000), messages.locale())));
        quantity.setPromptText(messages.get("form.example", 3));
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
        model.load();
    }

    public void edit(SpareRow spare) {
        model.edit(spare);
        submit.setText(messages.get("form.saveChanges"));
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
        if (model.busyProperty().get()) {
            return;
        }
        DialogWindow.close(root);
    }

    // Typed text reaches the model at once, not only when the box commits it. The value is bound too: an editable
    // box with no value clears its text whenever its items change, and the choices arrive after the form is filled.
    private static void pickOrType(ComboBox<String> box, ObservableList<String> names, StringProperty chosen) {
        box.setItems(names);
        box.valueProperty().bindBidirectional(chosen);
        box.getEditor().textProperty().bindBidirectional(chosen);
    }

    private Node errorField(String key) {
        return switch (key) {
            case String value when value.startsWith("spare.name.") -> name;
            case String value when value.startsWith("spareType.name.") -> type;
            case String value when value.startsWith("spareBrand.name.") -> brand;
            case String value when value.startsWith("spare.price.") || value.startsWith("money.") -> price;
            case String value
            when value.startsWith("spare.quantity.")
                    || value.startsWith("quantity.")
                    || value.equals("spareDialog.quantity.invalid") -> quantity;
            case "spare.description.tooLong" -> description;
            default -> null;
        };
    }
}

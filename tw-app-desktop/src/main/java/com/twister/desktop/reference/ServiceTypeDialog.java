package com.twister.desktop.reference;

import com.twister.desktop.shared.MessageLabels;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.reference.ServiceTypeRow;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The window to add or change a service; see {@link ServiceTypeDialogViewModel}. */
@FxView
@RequiredArgsConstructor
public class ServiceTypeDialog {

    private final ServiceTypeDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private TextField name;

    @FXML
    private TextField description;

    @FXML
    private TextField price;

    @FXML
    private Label error;

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        description.textProperty().bindBidirectional(model.descriptionProperty());
        price.textProperty().bindBidirectional(model.priceProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
    }

    public void edit(ServiceTypeRow service) {
        model.edit(service);
    }

    /** Whether the service was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
    }

    /** The id of the stored service, {@code null} unless it was {@linkplain #saved() saved}. */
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
}

package com.twister.desktop.backup;

import com.twister.desktop.shared.MessageLabels;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.time.Clock;
import javafx.beans.InvalidationListener;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** The owner chooses the copy to go back to; see {@link RestoreViewModel}. */
@FxView
public class RestoreDialog {

    private final RestoreViewModel model;
    private final FxMessages messages;
    private final CopiesList copies;

    @FXML
    private VBox root;

    @FXML
    private VBox list;

    @FXML
    private Label error;

    @FXML
    private Button restore;

    public RestoreDialog(RestoreViewModel model, FxMessages messages, Clock clock) {
        this.model = model;
        this.messages = messages;
        this.copies = new CopiesList(messages, clock.getZone());
    }

    @FXML
    void initialize() {
        list.getChildren().add(copies);
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        restore.disableProperty().bind(copies.selected().isNull().or(model.busyProperty()));
        model.copies().addListener((InvalidationListener) read -> copies.show(model.copies()));
        model.preparedProperty().addListener((observable, before, done) -> close());
        model.load();
    }

    /** Whether a copy waits for the next start. */
    public boolean prepared() {
        return model.preparedProperty().get();
    }

    @FXML
    void restore() {
        model.restore(copies.selected().get().file());
    }

    @FXML
    void close() {
        root.getScene().getWindow().hide();
    }
}

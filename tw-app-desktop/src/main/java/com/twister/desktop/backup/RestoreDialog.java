package com.twister.desktop.backup;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.time.Clock;
import javafx.application.Platform;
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

    @FXML
    private Button cancel;

    private Runnable onPrepared = () -> {};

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
        cancel.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.preparedProperty().addListener((observable, before, done) -> {
            close();
            Platform.runLater(onPrepared);
        });
        model.load();
    }

    /**
     * @param action closes the app, as a copy now waits for the next start. It runs also when the dialog was closed
     *     meanwhile, as the lock after a time without input does
     */
    public void onPrepared(Runnable action) {
        onPrepared = action;
    }

    @FXML
    void restore() {
        model.restore(copies.selected().get().file());
    }

    @FXML
    void close() {
        // Without a scene the dialog is closed already.
        if (root.getScene() != null) {
            DialogWindow.close(root);
        }
    }
}

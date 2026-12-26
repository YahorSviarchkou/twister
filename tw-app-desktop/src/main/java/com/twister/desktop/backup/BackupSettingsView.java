package com.twister.desktop.backup;

import com.twister.desktop.shared.MessageLabels;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.backup.BackupPlace;
import com.twister.workflow.backup.BackupStatus;
import java.io.File;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * The copies section of the settings screen, which places it among its own sections; see
 * {@link BackupSettingsViewModel}.
 */
@FxView
public class BackupSettingsView {

    private static final PseudoClass FAILING = PseudoClass.getPseudoClass("failing");

    private final BackupSettingsViewModel model;
    private final Notifier notifier;
    private final Dialogs dialogs;
    private final FxMessages messages;
    private final DateTimeFormatter times;

    @FXML
    private VBox root;

    @FXML
    private Label mainFolder;

    @FXML
    private Label mainState;

    @FXML
    private Label secondFolder;

    @FXML
    private Label secondState;

    @FXML
    private Button choose;

    @FXML
    private Button stop;

    @FXML
    private Button copy;

    @FXML
    private Label error;

    public BackupSettingsView(
            BackupSettingsViewModel model, Notifier notifier, Dialogs dialogs, FxMessages messages, Clock clock) {
        this.model = model;
        this.notifier = notifier;
        this.dialogs = dialogs;
        this.messages = messages;
        this.times = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(clock.getZone());
    }

    @FXML
    void initialize() {
        root.visibleProperty().bind(model.shownProperty());
        root.managedProperty().bind(root.visibleProperty());
        stop.managedProperty().bind(stop.visibleProperty());
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        for (Button button : new Button[] {choose, stop, copy}) {
            button.disableProperty().bind(model.busyProperty());
        }
        model.statusProperty().addListener((observable, before, status) -> show(status));
        model.doneKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                notifier.success(key);
            }
        });
        model.load();
    }

    private void show(BackupStatus status) {
        if (status.main() == null) {
            return;
        }
        show(status.main(), mainFolder, mainState);
        BackupPlace second = status.second();
        stop.setVisible(second != null);
        choose.setText(messages.get(second == null ? "backups.second.choose" : "backups.second.change"));
        if (second == null) {
            secondFolder.setText(messages.get("backups.second.none"));
            showState(secondState, messages.get("backups.second.why"), false);
        } else {
            show(second, secondFolder, secondState);
        }
    }

    private void show(BackupPlace place, Label folder, Label state) {
        folder.setText(place.folder().toString());
        String last = place.lastCopy() == null
                ? messages.get("backups.never")
                : messages.get("backups.last", times.format(place.lastCopy()));
        Instant failing = place.failingSince();
        showState(
                state,
                failing == null ? last : last + " " + messages.get("backups.failing", times.format(failing)),
                failing != null);
    }

    private static void showState(Label label, String text, boolean failing) {
        label.setText(text);
        label.pseudoClassStateChanged(FAILING, failing);
        label.setGraphic(failing ? new FontIcon(Feather.ALERT_TRIANGLE) : null);
    }

    /** Moves the focus here, for a screen that leads to this section. */
    public void focus() {
        copy.requestFocus();
    }

    @FXML
    void chooseSecondFolder() {
        var chooser = new DirectoryChooser();
        chooser.setTitle(messages.get("backups.second.choose.title"));
        BackupPlace second = model.statusProperty().get().second();
        // The dialog fails on a folder that is not there, and asking a drive that is away may freeze the window.
        if (second != null && second.failingSince() == null && Files.isDirectory(second.folder())) {
            chooser.setInitialDirectory(second.folder().toFile());
        }
        File chosen = chooser.showDialog(root.getScene().getWindow());
        if (chosen != null) {
            model.useSecondFolder(chosen.toPath());
        }
    }

    @FXML
    void stopSecondFolder() {
        model.useSecondFolder(null);
    }

    @FXML
    void restore() {
        dialogs.showModal(
                RestoreDialog.class, "backups.restore.title", dialog -> dialog.onPrepared(this::closeForRestore));
    }

    private void closeForRestore() {
        dialogs.info("backups.restore.closing");
        Platform.exit();
    }

    @FXML
    void copyNow() {
        model.copyNow();
    }
}

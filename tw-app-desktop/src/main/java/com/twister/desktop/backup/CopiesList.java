package com.twister.desktop.backup;

import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.backup.DatabaseCopy;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/** The copies to choose one from, by the time they were made, and a file from elsewhere such as another PC. */
class CopiesList extends VBox {

    private final ListView<DatabaseCopy> list = new ListView<>();
    private final FxMessages messages;

    CopiesList(FxMessages messages, ZoneId zone) {
        this.messages = messages;
        var times = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(zone);
        list.setId("copies");
        list.setPrefSize(440, 220);
        list.setPlaceholder(wrapped(messages.get("backups.restore.none")));
        list.setCellFactory(view -> new CopyCell(times));
        var other = new Button(messages.get("backups.restore.other"));
        other.setId("otherFile");
        other.setOnAction(event -> chooseFile());
        getStyleClass().add("tw-copies");
        getChildren().addAll(list, other);
    }

    void show(List<DatabaseCopy> copies) {
        list.getItems().setAll(copies);
        list.getSelectionModel().selectFirst();
    }

    ReadOnlyObjectProperty<DatabaseCopy> selected() {
        return list.getSelectionModel().selectedItemProperty();
    }

    private void chooseFile() {
        var chooser = new FileChooser();
        chooser.setTitle(messages.get("backups.restore.other.title"));
        chooser.getExtensionFilters()
                .add(new FileChooser.ExtensionFilter(messages.get("backups.restore.other.files"), "*.db"));
        File chosen = chooser.showOpenDialog(getScene().getWindow());
        if (chosen != null) {
            add(chosen.toPath());
        }
    }

    void add(Path file) {
        var copy = new DatabaseCopy(file, changedAt(file));
        if (!list.getItems().contains(copy)) {
            list.getItems().addFirst(copy);
        }
        list.getSelectionModel().select(copy);
        list.scrollTo(copy);
    }

    private static Instant changedAt(Path file) {
        try {
            return Files.getLastModifiedTime(file).toInstant();
        } catch (IOException e) {
            // The file is checked, and refused with a reason, once it is to be restored.
            return Instant.EPOCH;
        }
    }

    static Label wrapped(String text) {
        var label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(USE_PREF_SIZE);
        return label;
    }

    private static final class CopyCell extends ListCell<DatabaseCopy> {

        private final DateTimeFormatter times;
        private final Label time = new Label();
        private final Label file = new Label();
        private final VBox content = new VBox(time, file);

        CopyCell(DateTimeFormatter times) {
            this.times = times;
            file.getStyleClass().add("tw-copies-file");
            // Not wider than the list: the start of a long path is cut instead.
            file.setTextOverrun(OverrunStyle.LEADING_ELLIPSIS);
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(DatabaseCopy copy, boolean empty) {
            super.updateItem(copy, empty);
            if (empty || copy == null) {
                setGraphic(null);
                return;
            }
            time.setText(times.format(copy.madeAt()));
            file.setText(copy.file().toString());
            setGraphic(content);
        }
    }
}

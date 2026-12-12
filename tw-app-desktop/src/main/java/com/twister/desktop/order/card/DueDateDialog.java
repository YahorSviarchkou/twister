package com.twister.desktop.order.card;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import javafx.fxml.FXML;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/** The window to move the due date; see {@link DueDateDialogViewModel}. */
@FxView
public class DueDateDialog {

    private final DueDateDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private DatePicker dueDate;

    @FXML
    private Label error;

    public DueDateDialog(DueDateDialogViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        // The picker formats in the JVM's language otherwise, not in the one selected in Twister.
        var format = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(messages.locale());
        dueDate.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : format.format(date);
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                try {
                    return LocalDate.parse(text.strip(), format);
                } catch (DateTimeParseException notADate) {
                    return null;
                }
            }
        });
        dueDate.valueProperty().bindBidirectional(model.dueDateProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
    }

    public void prepare(OrderId id, OrderStatus status, LocalDate current) {
        model.prepare(id, status, current);
    }

    public void whenStale(Runnable action) {
        model.errorKeyProperty().addListener((observable, before, key) -> {
            if ("order.stale".equals(key)) {
                if (root.getScene() != null) {
                    close();
                }
                action.run();
            }
        });
    }

    /** Whether the date was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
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

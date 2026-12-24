package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.app.FxPlatform;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The picker with its real skin, which reads the typed text when the focus leaves it. */
class DateFieldsTest {

    private static final LocalDate PROMISED = LocalDate.of(2026, 12, 28);

    private final SimpleStringProperty errorKey = new SimpleStringProperty();
    private DatePicker picker;
    private Button next;
    private Stage stage;

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @BeforeEach
    void aPickerWithADateInAWindow() throws Exception {
        call(() -> {
            picker = new DatePicker();
            next = new Button("Next");
            var clock = Clock.fixed(Instant.parse("2026-12-24T10:00:00Z"), ZoneOffset.UTC);
            DateFields.bind(picker, new LocalizedDates(Locale.US, clock), errorKey);
            picker.setValue(PROMISED);
            stage = new Stage();
            stage.setScene(new Scene(new VBox(picker, next)));
            stage.show();
            stage.requestFocus();
            picker.requestFocus();
            return null;
        });
    }

    @AfterEach
    void closeTheWindow() throws Exception {
        call(() -> {
            stage.hide();
            return null;
        });
    }

    @Test
    void aTypedDateIsTakenWhenTheFocusLeaves() throws Exception {
        typeAndLeave("12/30/26");

        assertThat(picker.getValue()).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(picker.getEditor().getText()).isEqualTo("Dec 30, 2026");
        assertThat(errorKey.get()).isNull();
    }

    @Test
    void textThatIsNoDateStaysWithAnErrorAndTheOldDateIsGone() throws Exception {
        typeAndLeave("30/12/26");

        assertThat(picker.getValue()).isNull();
        assertThat(picker.getEditor().getText()).isEqualTo("30/12/26");
        assertThat(errorKey.get()).isEqualTo(DateFields.UNREADABLE);

        call(() -> {
            picker.requestFocus();
            return null;
        });
        typeAndLeave("12/30/26");

        assertThat(picker.getValue()).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(errorKey.get()).isNull();
    }

    @Test
    void aShortcutReadsTheTextWithoutLeavingThePicker() throws Exception {
        LocalDate read = call(() -> {
            picker.getEditor().setText("30/12/26");
            picker.commitValue();
            return picker.getValue();
        });

        assertThat(read).isNull();
        call(() -> null);
        assertThat(picker.getEditor().getText()).isEqualTo("30/12/26");
        assertThat(errorKey.get()).isEqualTo(DateFields.UNREADABLE);
    }

    @Test
    void anEmptiedPickerHasNoDateAndNoError() throws Exception {
        typeAndLeave("");

        assertThat(picker.getValue()).isNull();
        assertThat(errorKey.get()).isNull();
    }

    private void typeAndLeave(String text) throws Exception {
        call(() -> {
            assertThat(picker.isFocused()).isTrue();
            picker.getEditor().setText(text);
            next.requestFocus();
            return null;
        });
        // The refusal comes in its own turn of the FX thread.
        call(() -> null);
    }

    private static <T> T call(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}

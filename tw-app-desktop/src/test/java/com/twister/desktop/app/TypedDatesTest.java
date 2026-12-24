package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.intake.IntakeView;
import com.twister.desktop.intake.IntakeViewModel;
import com.twister.desktop.order.card.DueDateDialog;
import com.twister.desktop.order.card.DueDateDialogViewModel;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.ui.DateFields;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.order.support.TestWorkflow;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

/**
 * Issue 222: a date typed and confirmed without leaving the field. Enter, a shortcut and a click reach the screen
 * before the picker has read its text, so the order kept the date chosen before.
 */
class TypedDatesTest {

    private static final FxMessages MESSAGES = new FxMessages(keysAsTexts(), Locale.US);

    private final CustomerCardTestWorkflow people = new CustomerCardTestWorkflow();
    private final TestWorkflow orders = people.orders;
    private Stage stage;
    private DatePicker picker;

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @AfterEach
    void closeTheWindow() throws Exception {
        call(() -> {
            stage.hide();
            return null;
        });
    }

    @Test
    void enterInTheDueDateDialogSavesTheTypedDateAndNotTheOldOne() throws Exception {
        OrderId id = orders.newOrder();
        var model = new DueDateDialogViewModel(orders.changeDueDate, orders.openOrder, new DirectBackground());
        var dialog = new DueDateDialog(model, MESSAGES, orders.clock);
        open(DueDateDialog.class, dialog);
        call(() -> {
            dialog.prepare(id, TestWorkflow.DUE);
            return null;
        });

        typeAndPress("30/12/26", KeyCode.ENTER, false);

        assertThat(stage.isShowing()).isTrue();
        assertThat(model.errorKeyProperty().get()).isEqualTo(DateFields.UNREADABLE);
        assertThat(orders.stored(id).dueDate()).isEqualTo(TestWorkflow.DUE);

        typeAndPress("12/30/26", KeyCode.ENTER, false);

        assertThat(stage.isShowing()).isFalse();
        assertThat(orders.stored(id).dueDate()).isEqualTo(TestWorkflow.TODAY.withDayOfMonth(30));
    }

    @Test
    void theIntakeAcceptsWithTheTypedDateAndNeverWithTheOldOne() throws Exception {
        IntakeViewModel model = intakeOfAPuncture();

        typeAndPress("30/12/26", KeyCode.S, true);

        assertThat(orders.orders.all()).isEmpty();
        assertThat(model.errorKeyProperty().get()).isEqualTo(DateFields.UNREADABLE);
        var accept = (Button) stage.getScene().lookup("#accept");
        assertThat(accept.isDisabled()).isTrue();

        // Corrected with the focus still in the field: the button is there to be pressed.
        call(() -> {
            picker.getEditor().setText("12/30/26");
            assertThat(accept.isDisabled()).isFalse();
            accept.fire();
            return null;
        });

        assertThat(orders.stored(model.acceptedProperty().get().id()).dueDate())
                .isEqualTo(TestWorkflow.TODAY.withDayOfMonth(30));
    }

    private IntakeViewModel intakeOfAPuncture() throws Exception {
        var ivanova = people.customer("Ivanova", "Anna", "+375291234567");
        var cube = people.vehicle(ivanova, "Blue Cube");
        var model = new IntakeViewModel(
                people.find,
                people.show,
                people.register,
                people.registerVehicle,
                orders.accept,
                people.vehicleChoices,
                people.addVehicleBrand,
                orders.clock,
                new DirectBackground());
        open(IntakeView.class, new IntakeView(model, MESSAGES, null, null, orders.clock));
        call(() -> {
            model.startFor(ivanova, cube);
            model.complaintProperty().set("Puncture");
            model.dueInDays(2);
            return null;
        });
        return model;
    }

    private void open(Class<?> view, Object controller) throws Exception {
        call(() -> {
            var loader = new FXMLLoader(view.getResource(view.getSimpleName() + ".fxml"));
            loader.setControllerFactory(type -> controller);
            loader.setResources(new KeysAsTexts());
            stage = new Stage();
            stage.setScene(new Scene(loader.<Parent>load()));
            stage.show();
            picker = (DatePicker) stage.getScene().lookup("#dueDate");
            return null;
        });
    }

    private void typeAndPress(String text, KeyCode key, boolean control) throws Exception {
        call(() -> {
            picker.requestFocus();
            picker.getEditor().setText(text);
            for (var type : List.of(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED)) {
                Event.fireEvent(picker, new KeyEvent(type, "", "", key, false, control, false, false));
            }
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

    private static StaticMessageSource keysAsTexts() {
        var source = new StaticMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        return source;
    }

    private static final class KeysAsTexts extends ResourceBundle {

        @Override
        protected Object handleGetObject(String key) {
            return key;
        }

        @Override
        public boolean containsKey(String key) {
            return true;
        }

        @Override
        public Enumeration<String> getKeys() {
            return Collections.emptyEnumeration();
        }
    }
}

package com.twister.desktop.order.card;

import com.twister.desktop.shared.Background;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.ChangeDueDateHandler;
import java.time.LocalDate;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** Moves the day the vehicle is promised back. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class DueDateDialogViewModel {

    private final ChangeDueDateHandler change;
    private final Background background;

    private final ObjectProperty<LocalDate> dueDate = new SimpleObjectProperty<>();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private OrderId orderId;
    private OrderStatus expectedStatus;

    public DueDateDialogViewModel(ChangeDueDateHandler change, Background background) {
        this.change = change;
        this.background = background;
    }

    /** Starts from the date promised now. */
    public void prepare(OrderId id, OrderStatus status, LocalDate current) {
        orderId = id;
        expectedStatus = status;
        dueDate.set(current);
    }

    public void save() {
        var command = new ChangeDueDate(orderId, expectedStatus, dueDate.get());
        background.run(
                () -> {
                    change.handle(command);
                    return null;
                },
                done -> {
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    public ObjectProperty<LocalDate> dueDateProperty() {
        return dueDate;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Becomes true once the date is stored; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

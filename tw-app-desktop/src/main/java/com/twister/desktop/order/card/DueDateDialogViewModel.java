package com.twister.desktop.order.card;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.ui.DateFields;
import com.twister.domain.order.OrderId;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.ChangeDueDateHandler;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OpenOrderHandler;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Moves the day the vehicle is promised back. The move names the date the user saw, so that it never overwrites a
 * move made meanwhile; when that happens the window keeps the chosen date, shows the stored one next to it, moves from
 * that one on the next try and lets the card refresh.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class DueDateDialogViewModel {

    /** Refusals that mean the order changed since the window opened. */
    private static final Set<String> CHANGED_MEANWHILE = Set.of("order.dueDate.changed", "order.stale");

    private final ChangeDueDateHandler change;
    private final OpenOrderHandler open;
    private final Background background;

    private final ObjectProperty<LocalDate> dueDate = new SimpleObjectProperty<>();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyObjectWrapper<LocalDate> storedDueDate = new ReadOnlyObjectWrapper<>();
    private OrderId orderId;
    private LocalDate expectedDueDate;
    private Runnable onChangedMeanwhile = () -> {};

    public DueDateDialogViewModel(ChangeDueDateHandler change, OpenOrderHandler open, Background background) {
        this.change = change;
        this.open = open;
        this.background = background;
    }

    /** Starts from the date promised now, as the card shows it. */
    public void prepare(OrderId id, LocalDate current) {
        orderId = id;
        expectedDueDate = current;
        storedDueDate.set(null);
        dueDate.set(current);
    }

    /** Called when a save was refused because the order changed meanwhile, so that the card shows it as it is now. */
    public void whenChangedMeanwhile(Runnable action) {
        onChangedMeanwhile = Objects.requireNonNull(action, "action");
    }

    public void save() {
        if (busy.get() || saved.get()) {
            return;
        }
        if (dueDate.get() == null) {
            // Next to text that is no date, "choose a day" would be the less helpful message.
            if (!DateFields.UNREADABLE.equals(errorKey.get())) {
                errorKey.set("order.dueDate.missing");
            }
            return;
        }
        var command = new ChangeDueDate(orderId, expectedDueDate, dueDate.get());
        busy.set(true);
        background.run(
                () -> {
                    change.handle(command);
                    return null;
                },
                done -> {
                    busy.set(false);
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> {
                    errorKey.set(refused.messageKey());
                    if (CHANGED_MEANWHILE.contains(refused.messageKey())) {
                        showStoredDate();
                    } else {
                        busy.set(false);
                    }
                });
    }

    /**
     * Reads the order once and shows its date next to the chosen one; only then does the next save move from it, so
     * the user never overwrites a date they have not seen. The buttons wait until it is shown.
     */
    private void showStoredDate() {
        OrderId id = orderId;
        background.run(
                () -> open.handle(new OpenOrder(id)).order().dueDate(),
                stored -> {
                    storedDueDate.set(stored);
                    expectedDueDate = stored;
                    busy.set(false);
                    onChangedMeanwhile.run();
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                });
    }

    /**
     * The date stored now, read after a save was refused because someone moved it; {@code null} until then. The next
     * save moves from this date.
     */
    public ReadOnlyObjectProperty<LocalDate> storedDueDateProperty() {
        return storedDueDate.getReadOnlyProperty();
    }

    /** Whether the date is being stored or the stored one read; the buttons wait. */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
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

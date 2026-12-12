package com.twister.desktop.order.card;

import com.twister.desktop.shared.Background;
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
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Moves the day the vehicle is promised back. The move names the date the user saw, so that it never overwrites a
 * move made meanwhile; when that happens the window keeps the chosen date, reads the stored one for the next try and
 * lets the card refresh.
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
        dueDate.set(current);
    }

    /** Called when a save was refused because the order changed meanwhile, so that the card shows it as it is now. */
    public void whenChangedMeanwhile(Runnable action) {
        onChangedMeanwhile = Objects.requireNonNull(action, "action");
    }

    public void save() {
        var command = new ChangeDueDate(orderId, expectedDueDate, dueDate.get());
        background.run(
                () -> {
                    change.handle(command);
                    return null;
                },
                done -> {
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> {
                    errorKey.set(refused.messageKey());
                    if (CHANGED_MEANWHILE.contains(refused.messageKey())) {
                        readStoredDate();
                        onChangedMeanwhile.run();
                    }
                });
    }

    /** The next save moves from the stored date, the one the refreshed card shows; the chosen date stays. */
    private void readStoredDate() {
        OrderId id = orderId;
        background.run(
                () -> open.handle(new OpenOrder(id)).order().dueDate(),
                stored -> expectedDueDate = stored,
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

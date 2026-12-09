package com.twister.desktop.order.card;

import com.twister.desktop.shared.Background;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemId;
import com.twister.workflow.order.DeclineExtraWork;
import com.twister.workflow.order.DeclineExtraWorkHandler;
import com.twister.workflow.order.OrderCard;
import java.util.Objects;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** Records that the customer declined one item of extra work; the note, if any, goes into the item's history. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class DeclineExtraWorkDialogViewModel {

    private final DeclineExtraWorkHandler decline;
    private final Background background;

    private final ReadOnlyObjectWrapper<OrderCard.Item> item = new ReadOnlyObjectWrapper<>();
    private final StringProperty note = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private Runnable onSaved = () -> {};
    private OrderId orderId;

    public DeclineExtraWorkDialogViewModel(DeclineExtraWorkHandler decline, Background background) {
        this.decline = decline;
        this.background = background;
    }

    /** The proposed item of the order that the customer declined. */
    public void prepare(OrderId id, OrderCard.Item proposed) {
        orderId = id;
        item.set(proposed);
    }

    /** Stores the decision once; a blank note is no note. While it runs, and after it succeeded, saving does nothing. */
    public void save() {
        if (busy.get() || saved.get()) {
            return;
        }
        OrderId id = orderId;
        WorkItemId itemId = item.get().id();
        String text =
                note.get() == null || note.get().isBlank() ? null : note.get().strip();
        busy.set(true);
        background.run(
                () -> {
                    decline.handle(new DeclineExtraWork(id, itemId, text));
                    return null;
                },
                done -> {
                    busy.set(false);
                    errorKey.set(null);
                    saved.set(true);
                    onSaved.run();
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                });
    }

    /** Called once the decision is stored, even if the window was closed meanwhile. */
    public void whenSaved(Runnable action) {
        onSaved = Objects.requireNonNull(action, "action");
    }

    /** Whether the decision is being stored now; the window keeps open and its buttons wait. */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    /** The item being declined. */
    public ReadOnlyObjectProperty<OrderCard.Item> itemProperty() {
        return item.getReadOnlyProperty();
    }

    /** Why the customer declined, as typed; optional. */
    public StringProperty noteProperty() {
        return note;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Becomes true once the decision is stored; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

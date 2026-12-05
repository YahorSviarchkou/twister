package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.ChangeOwnPin;
import com.twister.workflow.access.ChangeOwnPinHandler;
import com.twister.workflow.access.ResetPin;
import com.twister.workflow.access.ResetPinHandler;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * A new PIN: the signed-in person changes their own after typing the current one, or the owner resets the PIN of a
 * person who forgot theirs.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class ChangePinViewModel {

    private final ChangeOwnPinHandler changeOwn;
    private final ResetPinHandler reset;
    private final Background background;

    private final StringProperty current = new SimpleStringProperty("");
    private final StringProperty next = new SimpleStringProperty("");
    private final StringProperty repeat = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private UserId resetting;

    public ChangePinViewModel(ChangeOwnPinHandler changeOwn, ResetPinHandler reset, Background background) {
        this.changeOwn = changeOwn;
        this.reset = reset;
        this.background = background;
    }

    /** Sets a new PIN for this person without asking for the current one. */
    public void resetFor(UserId user) {
        resetting = user;
    }

    /** Whether the current PIN is asked for. */
    public boolean asksCurrent() {
        return resetting == null;
    }

    public void save() {
        if (!next.get().equals(repeat.get())) {
            errorKey.set("pin.mismatch");
            return;
        }
        Runnable action;
        try {
            Pin newPin = new Pin(next.get());
            if (asksCurrent()) {
                var command = new ChangeOwnPin(new Pin(current.get()), newPin);
                action = () -> changeOwn.handle(command);
            } else {
                var command = new ResetPin(resetting, newPin);
                action = () -> reset.handle(command);
            }
        } catch (DomainException e) {
            errorKey.set(e.messageKey());
            return;
        }
        background.run(
                () -> {
                    action.run();
                    return null;
                },
                done -> {
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    public StringProperty currentProperty() {
        return current;
    }

    public StringProperty nextProperty() {
        return next;
    }

    public StringProperty repeatProperty() {
        return repeat;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Becomes true once the PIN is stored; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

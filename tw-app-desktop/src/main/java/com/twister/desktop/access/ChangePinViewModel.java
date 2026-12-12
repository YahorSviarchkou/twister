package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.ChangeOwnPin;
import com.twister.workflow.access.ChangeOwnPinHandler;
import com.twister.workflow.access.ResetPin;
import com.twister.workflow.access.ResetPinHandler;
import com.twister.workflow.access.SetMissingOwnPin;
import com.twister.workflow.access.SetMissingOwnPinHandler;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * A new PIN: the signed-in person changes their own after typing the current one, sets their first one if they signed
 * in by name without having one, or the owner resets the PIN of a person who forgot theirs.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class ChangePinViewModel {

    private final ChangeOwnPinHandler changeOwn;
    private final SetMissingOwnPinHandler setMissing;
    private final ResetPinHandler reset;
    private final Background background;

    private final StringProperty current = new SimpleStringProperty("");
    private final StringProperty next = new SimpleStringProperty("");
    private final StringProperty repeat = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private Mode mode = Mode.CHANGE_OWN;
    private UserId resetting;

    public ChangePinViewModel(
            ChangeOwnPinHandler changeOwn,
            SetMissingOwnPinHandler setMissing,
            ResetPinHandler reset,
            Background background) {
        this.changeOwn = changeOwn;
        this.setMissing = setMissing;
        this.reset = reset;
        this.background = background;
    }

    /** Sets a new PIN for this person without asking for the current one. */
    public void resetFor(UserId user) {
        mode = Mode.RESET;
        resetting = user;
    }

    /** Sets the first PIN of the signed-in person, who has none, so there is no current one to ask for. */
    public void setMissing() {
        mode = Mode.SET_MISSING;
        resetting = null;
    }

    /** Whether the current PIN is asked for. */
    public boolean asksCurrent() {
        return mode == Mode.CHANGE_OWN;
    }

    /**
     * The message key of the note to show once the person's own PIN is stored; {@code null} after a reset, as the
     * screen that asked for it shows the result.
     */
    public String savedNoteKey() {
        return switch (mode) {
            case CHANGE_OWN -> "pin.changed";
            case SET_MISSING -> "pin.set";
            case RESET -> null;
        };
    }

    public void save() {
        if (!next.get().equals(repeat.get())) {
            errorKey.set("pin.mismatch");
            return;
        }
        Runnable action;
        try {
            Pin newPin = new Pin(next.get());
            action = switch (mode) {
                case CHANGE_OWN -> {
                    var command = new ChangeOwnPin(new Pin(current.get()), newPin);
                    yield () -> changeOwn.handle(command);
                }
                case SET_MISSING -> {
                    var command = new SetMissingOwnPin(newPin);
                    yield () -> setMissing.handle(command);
                }
                case RESET -> {
                    var command = new ResetPin(resetting, newPin);
                    yield () -> reset.handle(command);
                }
            };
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

    private enum Mode {
        CHANGE_OWN,
        SET_MISSING,
        RESET
    }
}

package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.ChangeOwnPin;
import com.twister.workflow.access.ChangeOwnPinHandler;
import com.twister.workflow.access.ResetPin;
import com.twister.workflow.access.ResetPinHandler;
import com.twister.workflow.access.SetMissingOwnPin;
import com.twister.workflow.access.SetMissingOwnPinHandler;
import com.twister.workflow.access.UserSummary;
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

    private static final String ALREADY_SET = "access.pin.alreadySet";

    private final ChangeOwnPinHandler changeOwn;
    private final SetMissingOwnPinHandler setMissing;
    private final ResetPinHandler reset;
    private final Background background;
    private final DesktopSession session;

    private final StringProperty current = new SimpleStringProperty("");
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final StringProperty next = new SimpleStringProperty("");
    private final StringProperty repeat = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private boolean accountHasPin;
    private Mode mode = Mode.CHANGE_OWN;
    private UserSummary resetting;
    private long generation;

    public ChangePinViewModel(
            ChangeOwnPinHandler changeOwn,
            SetMissingOwnPinHandler setMissing,
            ResetPinHandler reset,
            Background background,
            DesktopSession session) {
        this.changeOwn = changeOwn;
        this.setMissing = setMissing;
        this.reset = reset;
        this.background = background;
        this.session = session;
    }

    /** Sets a new PIN for this person. For an owner the one who resets it types their own PIN. */
    public void resetFor(UserSummary user) {
        mode = Mode.RESET;
        resetting = user;
    }

    /**
     * Sets the first PIN of the signed-in person, who has none, so there is no current one to ask for. Only for the
     * person signed in now: once someone else signs in, saving does nothing.
     */
    public void setMissing() {
        mode = Mode.SET_MISSING;
        resetting = null;
        generation = session.generation();
    }

    /** Whether the PIN of the signed-in person is asked for. */
    public boolean asksCurrent() {
        return mode == Mode.CHANGE_OWN || asksAsOwner();
    }

    /** Whether the signed-in owner confirms the new PIN of another owner with their own. */
    public boolean asksAsOwner() {
        return mode == Mode.RESET && resetting.roles().contains(Role.OWNER);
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
        if (busy.get() || saved.get()) {
            return;
        }
        boolean forOpener = mode == Mode.SET_MISSING;
        long opened = generation;
        if (forOpener && !session.isCurrent(opened)) {
            return;
        }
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
                    var command =
                            new ResetPin(resetting.userId(), newPin, asksAsOwner() ? new Pin(current.get()) : null);
                    yield () -> reset.handle(command);
                }
            };
        } catch (DomainException e) {
            errorKey.set(e.messageKey());
            return;
        }
        busy.set(true);
        background.run(
                () -> {
                    // Checked again when the worker starts: a queued save must not run for the next person.
                    if (forOpener && !session.isCurrent(opened)) {
                        return false;
                    }
                    action.run();
                    return true;
                },
                ran -> {
                    busy.set(false);
                    if (ran) {
                        errorKey.set(null);
                        accountHasPin = forOpener;
                        saved.set(true);
                    }
                },
                refused -> {
                    busy.set(false);
                    current.set("");
                    if (forOpener && refused.messageKey().equals(ALREADY_SET)) {
                        // Set meanwhile, by an earlier save or elsewhere: the menu must offer the change from now on.
                        accountHasPin = true;
                        errorKey.set("pin.setMissing.alreadySet");
                    } else {
                        errorKey.set(refused.messageKey());
                    }
                },
                () -> busy.set(false));
    }

    /**
     * Whether the signed-in person is known to have a PIN after setting their first one: it is stored, or the use case
     * refused because they already had one.
     */
    public boolean accountHasPin() {
        return accountHasPin;
    }

    /** Whether a change is being stored: a second click must not store it, or count a wrong PIN, twice. */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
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

package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.SignInMode;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.ChangeSignInMode;
import com.twister.workflow.access.ChangeSignInModeHandler;
import com.twister.workflow.access.ChangeSignInModeResult;
import com.twister.workflow.access.ListUsers;
import com.twister.workflow.access.ListUsersHandler;
import com.twister.workflow.access.PeopleWithoutPin;
import com.twister.workflow.access.PeopleWithoutPinHandler;
import com.twister.workflow.access.UserSummary;
import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The owner switches PIN sign-in off or on after typing their PIN (tw-docs/adr/0010). Off: with more than one active
 * person the owner first confirms the warning that anyone could then sign in under any name, theirs included; the owner
 * may get a recovery code. On: the people without a PIN are listed, and the session ends after the switch. Nothing is
 * sent before the warning or the list has loaded; the use case checks the warning again.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class SignInModeViewModel {

    private final ChangeSignInModeHandler change;
    private final ListUsersHandler listUsers;
    private final PeopleWithoutPinHandler peopleWithoutPin;
    private final SignInModeState modes;
    private final DesktopSession session;
    private final Background background;

    private SignInMode target = SignInMode.NAME_PICK;
    private final ReadOnlyBooleanWrapper ready = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper warns = new ReadOnlyBooleanWrapper();
    private final BooleanProperty warningConfirmed = new SimpleBooleanProperty();
    private final ObservableList<String> withoutPin = FXCollections.observableArrayList();
    private final StringProperty pin = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper done = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper canSubmit = new ReadOnlyBooleanWrapper();
    private RecoveryCode issued;

    public SignInModeViewModel(
            ChangeSignInModeHandler change,
            ListUsersHandler listUsers,
            PeopleWithoutPinHandler peopleWithoutPin,
            SignInModeState modes,
            DesktopSession session,
            Background background) {
        this.change = change;
        this.listUsers = listUsers;
        this.peopleWithoutPin = peopleWithoutPin;
        this.modes = modes;
        this.session = session;
        this.background = background;
        canSubmit.bind(ready.and(busy.not()).and(warns.not().or(warningConfirmed)));
    }

    /** Switches to this mode; loads who the warning or the list is about. */
    public void prepare(SignInMode mode) {
        target = Objects.requireNonNull(mode);
        if (mode == SignInMode.NAME_PICK) {
            background.run(
                    () -> listUsers.handle(new ListUsers()).stream()
                            .filter(UserSummary::active)
                            .count(),
                    active -> {
                        warns.set(active > 1);
                        ready.set(true);
                    },
                    refused -> errorKey.set(refused.messageKey()));
        } else {
            background.run(
                    () -> peopleWithoutPin.handle(new PeopleWithoutPin()).stream()
                            .map(UserSummary::displayName)
                            .toList(),
                    names -> {
                        withoutPin.setAll(names);
                        ready.set(true);
                    },
                    refused -> errorKey.set(refused.messageKey()));
        }
    }

    public void submit() {
        if (!ready.get() || busy.get() || done.get()) {
            return;
        }
        if (warns.get() && !warningConfirmed.get()) {
            errorKey.set("signInMode.off.confirmRequired");
            return;
        }
        Pin typed;
        try {
            typed = new Pin(pin.get());
        } catch (DomainException e) {
            errorKey.set(e.messageKey());
            return;
        }
        long generation = session.generation();
        var owner = session.signedIn().map(Actor::userId).orElse(null);
        if (owner == null) {
            return;
        }
        busy.set(true);
        var command = new ChangeSignInMode(owner, target, typed, warningConfirmed.get());
        background.run(
                // Checked again when the worker starts: a queued request must not run for the next person.
                () -> session.isCurrent(generation) ? change.handle(command) : null,
                result -> finished(result, generation),
                refused -> {
                    busy.set(false);
                    pin.set("");
                    errorKey.set(refused.messageKey());
                    if (refused.messageKey().equals("access.signInMode.warningNotConfirmed")) {
                        warns.set(true); // someone was added after the preview
                    }
                },
                () -> busy.set(false));
    }

    private void finished(ChangeSignInModeResult result, long generation) {
        busy.set(false);
        pin.set("");
        if (result == null) {
            return; // dropped before it ran: the session changed
        }
        switch (result) {
            case ChangeSignInModeResult.Changed(var mode, var code, var version) -> {
                errorKey.set(null);
                modes.changed(mode, version);
                boolean current = session.isCurrent(generation);
                // With PIN back on, the owner's session ends, and so does one that someone got by name meanwhile.
                if (mode == SignInMode.PIN && (current || session.signedInByName())) {
                    session.lock();
                }
                if (!current) {
                    return; // signed out meanwhile: a code is for nobody at the PC now
                }
                issued = code.orElse(null);
                done.set(true);
            }
            case ChangeSignInModeResult.WrongPin() -> errorKey.set("signIn.pin.wrong");
            case ChangeSignInModeResult.Locked(var until) -> errorKey.set("signIn.locked");
        }
    }

    public SignInMode target() {
        return target;
    }

    /** Whether what the switch is about has loaded: the warning, or the people without a PIN. */
    public ReadOnlyBooleanProperty readyProperty() {
        return ready.getReadOnlyProperty();
    }

    /** Whether the owner must confirm the warning first: someone else works here too. */
    public ReadOnlyBooleanProperty warnsProperty() {
        return warns.getReadOnlyProperty();
    }

    public BooleanProperty warningConfirmedProperty() {
        return warningConfirmed;
    }

    /** The names of the active people who set their PIN at their first sign-in once PIN sign-in is on. */
    public ObservableList<String> withoutPin() {
        return withoutPin;
    }

    public StringProperty pinProperty() {
        return pin;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    /** Whether the switch can be sent: loaded, not running, and the warning confirmed if there is one. */
    public ReadOnlyBooleanProperty canSubmitProperty() {
        return canSubmit.getReadOnlyProperty();
    }

    /** Becomes true once the mode is switched; the window closes then. */
    public ReadOnlyBooleanProperty doneProperty() {
        return done.getReadOnlyProperty();
    }

    /** The recovery code the owner got switching PIN off, {@code null} if none. */
    public RecoveryCode issued() {
        return issued;
    }
}

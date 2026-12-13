package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Pin;
import com.twister.domain.access.SignInMode;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.SetOwnPin;
import com.twister.workflow.access.SetOwnPinHandler;
import com.twister.workflow.access.SignIn;
import com.twister.workflow.access.SignInByName;
import com.twister.workflow.access.SignInByNameHandler;
import com.twister.workflow.access.SignInHandler;
import com.twister.workflow.access.SignInResult;
import com.twister.workflow.access.UserTile;
import java.util.List;
import java.util.function.Supplier;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The sign-in screen. In PIN mode: pick your name, type your PIN on the keyboard or the keypad; a person without a PIN
 * sets one first. In name-pick mode a click on the name signs in (tw-docs/adr/0010).
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class SignInViewModel {

    static final int MAX_DIGITS = 6;

    private final SignInHandler signIn;
    private final SignInByNameHandler signInByName;
    private final SetOwnPinHandler setOwnPin;
    private final DesktopSession session;
    private final SignInPrompts prompts;
    private final SignInModeState modes;
    private final Background background;

    private final ReadOnlyObjectWrapper<SignInMode> mode = new ReadOnlyObjectWrapper<>(SignInMode.PIN);
    private final ObservableList<UserTile> people = FXCollections.observableArrayList();
    private final ObjectProperty<UserTile> selected = new SimpleObjectProperty<>();
    private final StringProperty pin = new SimpleStringProperty("");
    private final ReadOnlyBooleanWrapper settingPin = new ReadOnlyBooleanWrapper();
    private final StringProperty newPin = new SimpleStringProperty("");
    private final StringProperty newPinRepeat = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final BooleanProperty busy = new SimpleBooleanProperty();

    public SignInViewModel(
            SignInHandler signIn,
            SignInByNameHandler signInByName,
            SetOwnPinHandler setOwnPin,
            DesktopSession session,
            SignInPrompts prompts,
            SignInModeState modes,
            Background background) {
        this.signIn = signIn;
        this.signInByName = signInByName;
        this.setOwnPin = setOwnPin;
        this.session = session;
        this.prompts = prompts;
        this.modes = modes;
        this.background = background;
        selected.addListener((observable, before, now) -> {
            pin.set("");
            newPin.set("");
            newPinRepeat.set("");
            errorKey.set(null);
            // The tile already tells: nothing to type before the PIN is set.
            settingPin.set(now != null && mode.get() == SignInMode.PIN && !now.hasPin());
        });
    }

    /**
     * Shows these people for this mode. In PIN mode one alone is picked at once; never in name-pick mode, where picking
     * signs in, so signing out would sign the same person in again.
     */
    public void show(SignInMode signInMode, List<UserTile> tiles) {
        mode.set(signInMode);
        people.setAll(tiles);
        selected.set(signInMode == SignInMode.PIN && tiles.size() == 1 ? tiles.getFirst() : null);
    }

    public void press(char digit) {
        if (digit >= '0' && digit <= '9' && pin.get().length() < MAX_DIGITS) {
            pin.set(pin.get() + digit);
        }
    }

    public void backspace() {
        String digits = pin.get();
        if (!digits.isEmpty()) {
            pin.set(digits.substring(0, digits.length() - 1));
        }
    }

    /** In name-pick mode: signs this person in at once. */
    public void pick(UserTile person) {
        if (mode.get() != SignInMode.NAME_PICK || person == null || busy.get()) {
            return;
        }
        errorKey.set(null);
        busy.set(true);
        long generation = session.generation();
        background.run(
                () -> signInByName.handle(new SignInByName(person.userId())),
                result -> admitted(result, generation),
                this::refused,
                () -> busy.set(false));
    }

    private void admitted(SignInByName.Result result, long generation) {
        busy.set(false);
        // PIN sign-in came back while this one ran: the name alone no longer lets anyone in.
        if (result.settingsVersion() < modes.version() || !session.isCurrent(generation)) {
            return;
        }
        modes.update(new AccessSettings(SignInMode.NAME_PICK, result.settingsVersion()));
        session.signInByName(result.signedIn().actor(), result.signedIn().hasPin());
    }

    public void submit() {
        UserTile person = selected.get();
        if (mode.get() != SignInMode.PIN || person == null || busy.get() || settingPin.get()) {
            return;
        }
        Pin typed;
        try {
            typed = new Pin(pin.get());
        } catch (DomainException e) {
            errorKey.set(e.messageKey());
            return;
        }
        run(() -> signIn.handle(new SignIn(person.userId(), typed)), typed);
    }

    /** The "Set your PIN" step: the person without a PIN chooses one and is signed in with it. */
    public void setPin() {
        UserTile person = selected.get();
        if (person == null || busy.get() || !settingPin.get()) {
            return;
        }
        if (!newPin.get().equals(newPinRepeat.get())) {
            errorKey.set("pin.mismatch");
            return;
        }
        Pin chosen;
        try {
            chosen = new Pin(newPin.get());
        } catch (DomainException e) {
            errorKey.set(e.messageKey());
            return;
        }
        run(() -> setOwnPin.handle(new SetOwnPin(person.userId(), chosen)), chosen);
    }

    /** Leaves the "Set your PIN" step to pick another name. */
    public void back() {
        if (!busy.get()) {
            selected.set(null);
        }
    }

    private void run(Supplier<? extends SignInResult> work, Pin typed) {
        busy.set(true);
        long generation = session.generation();
        background.run(work, result -> finished(result, typed, generation), this::refused, () -> busy.set(false));
    }

    private void finished(SignInResult result, Pin typed, long generation) {
        busy.set(false);
        pin.set("");
        switch (result) {
            case SignInResult.SignedIn signedIn -> {
                errorKey.set(null);
                newPin.set("");
                newPinRepeat.set("");
                if (!session.isCurrent(generation)) {
                    return; // someone else signed in meanwhile
                }
                if (signedIn.recoveryCodeMissing()) {
                    prompts.offerCode(signedIn.actor().userId(), typed);
                }
                session.signIn(signedIn.actor());
            }
            case SignInResult.WrongPin() -> errorKey.set("signIn.pin.wrong");
            case SignInResult.PinNotSet() -> {
                // The list is older than the account: its PIN is not set yet, though the tile said otherwise.
                errorKey.set(null);
                settingPin.set(true);
            }
            case SignInResult.Locked(var until) -> errorKey.set("signIn.locked");
        }
    }

    private void refused(DomainException e) {
        busy.set(false);
        pin.set("");
        errorKey.set(e.messageKey());
    }

    public ReadOnlyObjectProperty<SignInMode> modeProperty() {
        return mode.getReadOnlyProperty();
    }

    public ObservableList<UserTile> people() {
        return people;
    }

    public ObjectProperty<UserTile> selectedProperty() {
        return selected;
    }

    public StringProperty pinProperty() {
        return pin;
    }

    /** Whether the picked person sets their first PIN instead of typing one. */
    public ReadOnlyBooleanProperty settingPinProperty() {
        return settingPin.getReadOnlyProperty();
    }

    public StringProperty newPinProperty() {
        return newPin;
    }

    public StringProperty newPinRepeatProperty() {
        return newPinRepeat;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    public BooleanProperty busyProperty() {
        return busy;
    }
}

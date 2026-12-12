package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Pin;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.SignIn;
import com.twister.workflow.access.SignInHandler;
import com.twister.workflow.access.SignInResult;
import com.twister.workflow.access.UserTile;
import java.util.List;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** The sign-in screen: pick your name, type your PIN on the keyboard or the keypad. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class SignInViewModel {

    static final int MAX_DIGITS = 6;

    private final SignInHandler signIn;
    private final DesktopSession session;
    private final SignInPrompts prompts;
    private final Background background;

    private final ObservableList<UserTile> people = FXCollections.observableArrayList();
    private final ObjectProperty<UserTile> selected = new SimpleObjectProperty<>();
    private final StringProperty pin = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final BooleanProperty busy = new SimpleBooleanProperty();

    public SignInViewModel(SignInHandler signIn, DesktopSession session, SignInPrompts prompts, Background background) {
        this.signIn = signIn;
        this.session = session;
        this.prompts = prompts;
        this.background = background;
        selected.addListener((observable, before, now) -> {
            pin.set("");
            errorKey.set(null);
        });
    }

    /** Shows these people; one alone is picked at once. */
    public void show(List<UserTile> tiles) {
        people.setAll(tiles);
        selected.set(tiles.size() == 1 ? tiles.getFirst() : null);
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

    public void submit() {
        UserTile person = selected.get();
        if (person == null || busy.get()) {
            return;
        }
        Pin typed;
        try {
            typed = new Pin(pin.get());
        } catch (DomainException e) {
            errorKey.set(e.messageKey());
            return;
        }
        busy.set(true);
        long generation = session.generation();
        background.run(
                () -> signIn.handle(new SignIn(person.userId(), typed)),
                result -> signedIn(result, typed, generation),
                this::refused,
                () -> busy.set(false));
    }

    private void signedIn(SignInResult result, Pin typed, long generation) {
        busy.set(false);
        pin.set("");
        switch (result) {
            case SignInResult.SignedIn signedIn -> {
                errorKey.set(null);
                if (!session.isCurrent(generation)) {
                    return; // someone else signed in meanwhile
                }
                if (signedIn.recoveryCodeMissing()) {
                    prompts.offerCode(signedIn.actor().userId(), typed);
                }
                session.signIn(signedIn.actor());
            }
            case SignInResult.WrongPin() -> errorKey.set("signIn.pin.wrong");
            case SignInResult.PinNotSet() -> errorKey.set("access.signIn.pinNotSet");
            case SignInResult.Locked(var until) -> errorKey.set("signIn.locked");
        }
    }

    private void refused(DomainException e) {
        busy.set(false);
        pin.set("");
        errorKey.set(e.messageKey());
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

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    public BooleanProperty busyProperty() {
        return busy;
    }
}

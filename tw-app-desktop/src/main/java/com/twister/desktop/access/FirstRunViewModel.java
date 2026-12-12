package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Pin;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.SetUpFirstOwner;
import com.twister.workflow.access.SetUpFirstOwnerHandler;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The first start: the owner enters their name and PIN and is signed in at once, after writing down their recovery
 * code.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class FirstRunViewModel {

    private final SetUpFirstOwnerHandler setUp;
    private final DesktopSession session;
    private final SignInPrompts prompts;
    private final Background background;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty pin = new SimpleStringProperty("");
    private final StringProperty pinRepeat = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final BooleanProperty busy = new SimpleBooleanProperty();

    public FirstRunViewModel(
            SetUpFirstOwnerHandler setUp, DesktopSession session, SignInPrompts prompts, Background background) {
        this.setUp = setUp;
        this.session = session;
        this.prompts = prompts;
        this.background = background;
    }

    public void submit() {
        if (busy.get()) {
            return;
        }
        if (!pin.get().equals(pinRepeat.get())) {
            errorKey.set("pin.mismatch");
            return;
        }
        SetUpFirstOwner command;
        try {
            command = new SetUpFirstOwner(name.get(), new Pin(pin.get()));
        } catch (DomainException e) {
            errorKey.set(e.messageKey());
            return;
        }
        busy.set(true);
        long generation = session.generation();
        background.run(
                () -> setUp.handle(command),
                owner -> {
                    busy.set(false);
                    errorKey.set(null);
                    pin.set("");
                    pinRepeat.set("");
                    if (!session.isCurrent(generation)) {
                        return; // the code stays unconfirmed, so the owner is offered a new one at sign-in
                    }
                    prompts.showCode(owner.actor().userId(), owner.code());
                    session.signIn(owner.actor());
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                },
                () -> busy.set(false));
    }

    public StringProperty nameProperty() {
        return name;
    }

    public StringProperty pinProperty() {
        return pin;
    }

    public StringProperty pinRepeatProperty() {
        return pinRepeat;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    public BooleanProperty busyProperty() {
        return busy;
    }
}

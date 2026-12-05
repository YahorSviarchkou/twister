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

/** The first start: the owner enters their name and PIN and is signed in at once. */
// TODO(discuss): recover owner access with a recovery code. A forgotten PIN of the only owner locks the staff
//  screen for good, and the threat model of tw-docs/adr/0010 allows a code shown once at this step.
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class FirstRunViewModel {

    private final SetUpFirstOwnerHandler setUp;
    private final DesktopSession session;
    private final Background background;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty pin = new SimpleStringProperty("");
    private final StringProperty pinRepeat = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final BooleanProperty busy = new SimpleBooleanProperty();

    public FirstRunViewModel(SetUpFirstOwnerHandler setUp, DesktopSession session, Background background) {
        this.setUp = setUp;
        this.session = session;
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
        background.run(
                () -> setUp.handle(command),
                owner -> {
                    busy.set(false);
                    errorKey.set(null);
                    session.signIn(owner);
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                });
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

package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Pin;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.DeactivateUser;
import com.twister.workflow.access.DeactivateUserHandler;
import com.twister.workflow.access.ReactivateUser;
import com.twister.workflow.access.ReactivateUserHandler;
import com.twister.workflow.access.UserSummary;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** Another owner leaves or comes back; the signed-in owner confirms it with their own PIN (tw-docs/adr/0010). */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class OwnerChangeViewModel {

    private final DeactivateUserHandler deactivate;
    private final ReactivateUserHandler reactivate;
    private final Background background;

    private final StringProperty pin = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private UserSummary owner;

    public OwnerChangeViewModel(
            DeactivateUserHandler deactivate, ReactivateUserHandler reactivate, Background background) {
        this.deactivate = deactivate;
        this.reactivate = reactivate;
        this.background = background;
    }

    /** An active owner leaves, one who has left comes back. */
    public void prepare(UserSummary owner) {
        this.owner = owner;
    }

    public void submit() {
        if (busy.get() || saved.get()) {
            return;
        }
        Pin typed;
        try {
            typed = new Pin(pin.get());
        } catch (DomainException malformed) {
            errorKey.set(malformed.messageKey());
            return;
        }
        Runnable change = owner.active()
                ? () -> deactivate.handle(new DeactivateUser(owner.userId(), typed))
                : () -> reactivate.handle(new ReactivateUser(owner.userId(), typed));
        busy.set(true);
        background.run(
                () -> {
                    change.run();
                    return null;
                },
                done -> {
                    busy.set(false);
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> {
                    busy.set(false);
                    pin.set("");
                    errorKey.set(refused.messageKey());
                },
                () -> busy.set(false));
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

    /** Becomes true once the change is stored; the window closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.ConfirmRecoveryCodeSaved;
import com.twister.workflow.access.ConfirmRecoveryCodeSavedHandler;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * A new recovery code, shown once (tw-docs/adr/0010). The owner confirms they wrote it down; closing the window
 * otherwise leaves it unconfirmed, and the next sign-in offers a new one.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class RecoveryCodeDialogViewModel {

    private final ConfirmRecoveryCodeSavedHandler confirm;
    private final Background background;

    private final ReadOnlyStringWrapper code = new ReadOnlyStringWrapper("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper confirmed = new ReadOnlyBooleanWrapper();
    private UserId owner;
    private RecoveryCode shown;

    public RecoveryCodeDialogViewModel(ConfirmRecoveryCodeSavedHandler confirm, Background background) {
        this.confirm = confirm;
        this.background = background;
    }

    public void show(UserId codeOwner, RecoveryCode recoveryCode) {
        owner = codeOwner;
        shown = recoveryCode;
        code.set(recoveryCode.formatted());
    }

    /** Drops the code once its window is closed, so nothing keeps the plain text. */
    public void forget() {
        owner = null;
        shown = null;
        code.set("");
    }

    /** Records that the owner wrote the code down; the window closes then. */
    public void confirm() {
        if (busy.get() || confirmed.get() || shown == null) {
            return;
        }
        busy.set(true);
        var command = new ConfirmRecoveryCodeSaved(owner, shown);
        background.run(
                () -> {
                    confirm.handle(command);
                    return null;
                },
                done -> {
                    busy.set(false);
                    errorKey.set(null);
                    confirmed.set(true);
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                },
                () -> busy.set(false));
    }

    /** The code as {@code XXXX-XXXX}. */
    public ReadOnlyStringProperty codeProperty() {
        return code.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty confirmedProperty() {
        return confirmed.getReadOnlyProperty();
    }
}

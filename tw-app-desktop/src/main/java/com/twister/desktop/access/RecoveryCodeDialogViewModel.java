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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * A new recovery code, shown once (tw-docs/adr/0010). The owner confirms they saved it; closing the window
 * otherwise leaves it unconfirmed, and the next sign-in offers a new one. The code can be copied, for a password
 * manager; closing the window takes it off the clipboard if it is still there (see {@link #forget()}).
 */
@Slf4j
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class RecoveryCodeDialogViewModel {

    private final ConfirmRecoveryCodeSavedHandler confirm;
    private final Background background;
    private final CodeClipboard clipboard;

    private final ReadOnlyStringWrapper code = new ReadOnlyStringWrapper("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper confirmed = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper copied = new ReadOnlyBooleanWrapper();
    private UserId owner;
    private RecoveryCode shown;

    @Autowired
    public RecoveryCodeDialogViewModel(ConfirmRecoveryCodeSavedHandler confirm, Background background) {
        this(confirm, background, CodeClipboard.system());
    }

    RecoveryCodeDialogViewModel(
            ConfirmRecoveryCodeSavedHandler confirm, Background background, CodeClipboard clipboard) {
        this.confirm = confirm;
        this.background = background;
        this.clipboard = clipboard;
    }

    public void show(UserId codeOwner, RecoveryCode recoveryCode) {
        owner = codeOwner;
        shown = recoveryCode;
        code.set(recoveryCode.formatted());
    }

    /**
     * Drops the code once its window is closed, so nothing keeps the plain text, and clears the clipboard if it still
     * holds exactly the code, however it got there. Anything else on the clipboard stays. Windows clipboard history
     * (Win+V) and cloud clipboard sync keep their copy; the owner accepted that (tw-docs/adr/0010, #154).
     */
    public void forget() {
        boolean wasShown = shown != null;
        String forgotten = code.get();
        copied.set(false);
        owner = null;
        shown = null;
        code.set("");
        if (!wasShown) {
            return;
        }
        try {
            if (forgotten.equals(clipboard.text())) {
                clipboard.clear();
            }
        } catch (RuntimeException failure) {
            // Without the message: it could quote the clipboard, which may hold the code.
            log.warn(
                    "Could not clear the recovery code from the clipboard ({})",
                    failure.getClass().getName());
        }
    }

    /** Puts the code, as shown, on the clipboard as plain text; {@link #copiedProperty()} confirms it. */
    public void copy() {
        if (shown == null) {
            return;
        }
        clipboard.put(code.get());
        copied.set(true);
    }

    /** Ends the confirmation of {@link #copy()}; the window calls it a moment after the last copy. */
    public void hideCopied() {
        copied.set(false);
    }

    /** Records that the owner saved the code; the window closes then. */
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

    /** Whether the window confirms that the code was just copied. */
    public ReadOnlyBooleanProperty copiedProperty() {
        return copied.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty confirmedProperty() {
        return confirmed.getReadOnlyProperty();
    }
}

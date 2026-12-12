package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.IssueRecoveryCode;
import com.twister.workflow.access.IssueRecoveryCodeHandler;
import com.twister.workflow.access.RecoveryCodeIssue;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** The signed-in owner replaces their recovery code after typing their PIN; the old code stops working at once. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class NewRecoveryCodeViewModel {

    private final IssueRecoveryCodeHandler issue;
    private final DesktopSession session;
    private final Background background;

    private final StringProperty pin = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper done = new ReadOnlyBooleanWrapper();
    private RecoveryCode issued;

    public NewRecoveryCodeViewModel(IssueRecoveryCodeHandler issue, DesktopSession session, Background background) {
        this.issue = issue;
        this.session = session;
        this.background = background;
    }

    public void submit() {
        if (busy.get() || issued != null) {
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
        var command = new IssueRecoveryCode(owner, typed);
        background.run(
                // Checked again when the worker starts: a queued request must not run for the next person.
                () -> session.isCurrent(generation) ? issue.handle(command) : null,
                result -> finished(result, generation),
                refused -> {
                    busy.set(false);
                    pin.set("");
                    errorKey.set(refused.messageKey());
                },
                () -> busy.set(false));
    }

    private void finished(RecoveryCodeIssue result, long generation) {
        busy.set(false);
        pin.set("");
        if (result == null) {
            return; // dropped before it ran: the session changed
        }
        switch (result) {
            case RecoveryCodeIssue.Issued(var code) -> {
                errorKey.set(null);
                if (!session.isCurrent(generation)) {
                    return; // signed out meanwhile: the code is for nobody at the PC now
                }
                issued = code;
                done.set(true);
            }
            case RecoveryCodeIssue.WrongPin() -> errorKey.set("signIn.pin.wrong");
            case RecoveryCodeIssue.Locked(var until) -> errorKey.set("signIn.locked");
        }
    }

    /** The new code, {@code null} until it is issued. */
    public RecoveryCode issued() {
        return issued;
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

    /** Becomes true once the new code is issued; the window closes then and the code is shown. */
    public ReadOnlyBooleanProperty issuedProperty() {
        return done.getReadOnlyProperty();
    }
}

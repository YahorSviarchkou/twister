package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Pin;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.RecoverWithCode;
import com.twister.workflow.access.RecoverWithCodeHandler;
import com.twister.workflow.access.RecoveryResult;
import java.util.Optional;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * An owner who forgot their PIN sets a new one with their recovery code and is signed in; the new code that replaces
 * the used one is shown before the app (tw-docs/adr/0010). Recovering while already signed in, the same person signs
 * in again: the shell sees no new person, so the caller shows the new code itself (see {@link #replacement()}).
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class RecoveryDialogViewModel {

    private static final int GROUP = 4;

    private final RecoverWithCodeHandler recover;
    private final DesktopSession session;
    private final SignInPrompts prompts;
    private final Background background;

    private final StringProperty code = new SimpleStringProperty("");
    private final StringProperty next = new SimpleStringProperty("");
    private final StringProperty repeat = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper recovered = new ReadOnlyBooleanWrapper();
    private UserId owner;
    private boolean inSession;
    private RecoveryCode replacement;
    private long replacementGeneration = -1;

    public RecoveryDialogViewModel(
            RecoverWithCodeHandler recover, DesktopSession session, SignInPrompts prompts, Background background) {
        this.recover = recover;
        this.session = session;
        this.prompts = prompts;
        this.background = background;
    }

    /**
     * The code as the field shows it while it is typed: normalised like {@link RecoveryCode#normalize}, with a hyphen
     * after the first four symbols.
     */
    public static String display(String typed) {
        String normalized = RecoveryCode.normalize(typed);
        return normalized.length() <= GROUP
                ? normalized
                : normalized.substring(0, GROUP) + "-" + normalized.substring(GROUP);
    }

    public void prepare(UserId forgetful) {
        prepare(forgetful, false);
    }

    /** @param signedIn whether the owner is signed in already, so the new code is left for the caller to show */
    public void prepare(UserId forgetful, boolean signedIn) {
        owner = forgetful;
        inSession = signedIn;
    }

    public void submit() {
        if (busy.get() || recovered.get()) {
            return;
        }
        if (!next.get().equals(repeat.get())) {
            errorKey.set("pin.mismatch");
            return;
        }
        RecoverWithCode command;
        try {
            RecoveryCode.parse(code.get());
            command = new RecoverWithCode(owner, code.get(), new Pin(next.get()));
        } catch (DomainException e) {
            errorKey.set(e.messageKey());
            return;
        }
        busy.set(true);
        long generation = session.generation();
        background.run(
                () -> recover.handle(command),
                result -> finished(result, generation),
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                },
                () -> busy.set(false));
    }

    private void finished(RecoveryResult result, long generation) {
        busy.set(false);
        switch (result) {
            case RecoveryResult.Recovered(var actor, var newCode) -> {
                errorKey.set(null);
                clear();
                recovered.set(true);
                // Someone signed in meanwhile: the new code is not shown to them; the owner, still without a saved
                // code, is offered one at their next sign-in.
                if (!session.isCurrent(generation)) {
                    return;
                }
                if (inSession) {
                    session.signIn(actor);
                    replacement = newCode;
                    replacementGeneration = session.generation();
                    return;
                }
                prompts.showCode(actor.userId(), newCode);
                session.signIn(actor);
            }
            case RecoveryResult.WrongCode() -> errorKey.set("recovery.code.wrong");
            case RecoveryResult.Locked(var until) -> errorKey.set("recovery.locked");
        }
    }

    /**
     * The code that replaced the used one after a recovery within a session, while that session lasts; empty otherwise.
     */
    public Optional<RecoveryCode> replacement() {
        return replacement != null && session.isCurrent(replacementGeneration)
                ? Optional.of(replacement)
                : Optional.empty();
    }

    private void clear() {
        code.set("");
        next.set("");
        repeat.set("");
    }

    public StringProperty codeProperty() {
        return code;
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

    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    /** Becomes true once the owner has a new PIN and is signed in; the window closes then. */
    public ReadOnlyBooleanProperty recoveredProperty() {
        return recovered.getReadOnlyProperty();
    }
}

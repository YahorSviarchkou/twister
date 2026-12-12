package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ConfirmRecoveryCodeSavedHandler {

    private final CurrentActor actor;
    private final UserAccounts users;
    private final RecoveryCodes codes;

    ConfirmRecoveryCodeSavedHandler(CurrentActor actor, UserAccounts users, RecoveryCodes codes) {
        this.actor = actor;
        this.users = users;
        this.codes = codes;
    }

    /**
     * @throws NotSignedInException if someone else is signed in now
     * @throws DomainException {@code access.recovery.replaced} if the owner's code is no longer the one shown
     */
    public void handle(ConfirmRecoveryCodeSaved command) {
        if (!actor.current().userId().equals(command.owner())) {
            throw new NotSignedInException();
        }
        UserAccount account = users.get(command.owner());
        if (account.recoveryCode().isPresent() && !codes.matches(account, command.code())) {
            throw new DomainException("access.recovery.replaced");
        }
        account.confirmRecoveryCodeSaved();
        users.save(account);
    }
}

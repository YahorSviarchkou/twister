package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ConfirmRecoveryCodeSavedHandler {

    private final CurrentActor actor;
    private final UserAccounts users;

    ConfirmRecoveryCodeSavedHandler(CurrentActor actor, UserAccounts users) {
        this.actor = actor;
        this.users = users;
    }

    public void handle(ConfirmRecoveryCodeSaved command) {
        UserAccount account = users.get(actor.current().userId());
        account.confirmRecoveryCodeSaved();
        users.save(account);
    }
}

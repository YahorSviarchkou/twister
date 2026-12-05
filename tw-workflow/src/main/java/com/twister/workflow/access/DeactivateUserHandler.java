package com.twister.workflow.access;

import com.twister.workflow.shared.UseCase;

@UseCase
public class DeactivateUserHandler {

    private final UserChanges changes;

    DeactivateUserHandler(UserChanges changes) {
        this.changes = changes;
    }

    public void handle(DeactivateUser command) {
        changes.change(command.userId(), (manager, account) -> {
            UserChanges.requireNotSelf(manager, account);
            account.deactivate();
        });
    }
}

package com.twister.workflow.access;

import com.twister.workflow.shared.UseCase;

@UseCase
public class ReactivateUserHandler {

    private final UserChanges changes;

    ReactivateUserHandler(UserChanges changes) {
        this.changes = changes;
    }

    public void handle(ReactivateUser command) {
        changes.change(command.userId(), (manager, account) -> account.reactivate());
    }
}

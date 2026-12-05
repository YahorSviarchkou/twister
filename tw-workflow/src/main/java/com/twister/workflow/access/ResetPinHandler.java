package com.twister.workflow.access;

import com.twister.workflow.shared.UseCase;

@UseCase
public class ResetPinHandler {

    private final UserChanges changes;
    private final PinHasher hasher;

    ResetPinHandler(UserChanges changes, PinHasher hasher) {
        this.changes = changes;
        this.hasher = hasher;
    }

    public void handle(ResetPin command) {
        changes.change(command.userId(), (manager, account) -> account.changePin(hasher.hash(command.pin())));
    }
}

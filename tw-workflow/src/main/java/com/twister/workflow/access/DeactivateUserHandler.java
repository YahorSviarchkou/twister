package com.twister.workflow.access;

import com.twister.domain.access.Role;
import com.twister.workflow.shared.UseCase;
import java.util.Optional;

@UseCase
public class DeactivateUserHandler {

    private final UserChanges changes;

    DeactivateUserHandler(UserChanges changes) {
        this.changes = changes;
    }

    public void handle(DeactivateUser command) {
        changes.change(command.userId(), (manager, account) -> {
            UserChanges.requireNotSelf(manager, account);
            if (!account.active()) {
                return Optional.empty();
            }
            account.deactivate();
            if (account.roles().contains(Role.OWNER)) {
                changes.confirmAsOwner(manager, command.ownerPin(), account);
            }
            return Optional.of(changes.event(AccessEventKind.USER_DEACTIVATED, account, manager));
        });
    }
}

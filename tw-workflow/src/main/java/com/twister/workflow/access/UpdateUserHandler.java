package com.twister.workflow.access;

import com.twister.domain.access.Role;
import com.twister.workflow.shared.UseCase;
import java.util.Set;

@UseCase
public class UpdateUserHandler {

    private final UserChanges changes;

    UpdateUserHandler(UserChanges changes) {
        this.changes = changes;
    }

    public void handle(UpdateUser command) {
        changes.change(command.userId(), (manager, account) -> {
            Set<Role> before = account.roles();
            account.update(command.displayName(), command.roles());
            // Owners may correct their own name, but not their own roles. The account is not saved on failure.
            if (!account.roles().equals(before)) {
                UserChanges.requireNotSelf(manager, account);
            }
        });
    }
}

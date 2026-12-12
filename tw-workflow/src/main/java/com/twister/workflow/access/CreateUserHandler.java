package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.shared.UseCase;

@UseCase
public class CreateUserHandler {

    private final UserChanges changes;
    private final PinHasher hasher;

    CreateUserHandler(UserChanges changes, PinHasher hasher) {
        this.changes = changes;
        this.hasher = hasher;
    }

    public UserId handle(CreateUser command) {
        changes.manager();
        var account =
                UserAccount.create(UserId.newId(), command.displayName(), command.roles(), hasher.hash(command.pin()));
        changes.save(account, false);
        return account.id();
    }
}

package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.UseCase;
import java.util.Optional;

@UseCase
public class ResetPinHandler {

    private final UserChanges changes;
    private final UserAccounts users;
    private final PinHasher hasher;

    ResetPinHandler(UserChanges changes, UserAccounts users, PinHasher hasher) {
        this.changes = changes;
        this.users = users;
        this.hasher = hasher;
    }

    public void handle(ResetPin command) {
        Actor manager = changes.manager();
        UserAccount account = users.get(command.userId());
        // Their own PIN changes with the current one, which keeps their recovery code.
        UserChanges.requireNotSelf(manager, account);
        boolean owner = account.roles().contains(Role.OWNER);
        if (owner) {
            changes.confirmAsOwner(manager, command.ownerPin(), account);
        }
        account.changePin(hasher.hash(command.pin()));
        if (owner) {
            account.dropRecoveryCode();
        }
        AccessEventKind kind = owner ? AccessEventKind.OWNER_PIN_RESET : AccessEventKind.USER_PIN_RESET;
        changes.save(account, account.isActiveOwner(), Optional.of(changes.event(kind, account, manager)));
    }
}

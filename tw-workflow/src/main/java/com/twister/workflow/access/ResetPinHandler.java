package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;

@UseCase
public class ResetPinHandler {

    private final UserChanges changes;
    private final UserAccounts users;
    private final PinHasher hasher;
    private final AccessEvents events;
    private final Clock clock;

    ResetPinHandler(UserChanges changes, UserAccounts users, PinHasher hasher, AccessEvents events, Clock clock) {
        this.changes = changes;
        this.users = users;
        this.hasher = hasher;
        this.events = events;
        this.clock = clock;
    }

    public void handle(ResetPin command) {
        Actor manager = changes.manager();
        UserAccount account = users.get(command.userId());
        // Their own PIN changes with the current one, which keeps their recovery code.
        UserChanges.requireNotSelf(manager, account);
        boolean owner = account.roles().contains(Role.OWNER);
        account.changePin(hasher.hash(command.pin()));
        if (owner) {
            account.dropRecoveryCode();
        }
        changes.save(account, account.isActiveOwner());
        if (owner) {
            events.record(
                    new AccessEvent(AccessEventKind.OWNER_PIN_RESET, account.id(), manager.userId(), clock.instant()));
        }
    }
}

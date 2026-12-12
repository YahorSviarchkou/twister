package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;

@UseCase
public class SetUpFirstOwnerHandler {

    private final UserAccounts users;
    private final PinHasher hasher;
    private final RecoveryCodes codes;
    private final AccessEvents events;
    private final Clock clock;

    SetUpFirstOwnerHandler(
            UserAccounts users, PinHasher hasher, RecoveryCodes codes, AccessEvents events, Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.codes = codes;
        this.events = events;
        this.clock = clock;
    }

    /**
     * @return the new owner, signed in at once, and their recovery code
     * @throws DomainException {@code access.setup.done} if any account exists, so nobody can add an owner later
     */
    public FirstOwner handle(SetUpFirstOwner command) {
        if (!users.all().isEmpty()) {
            throw new DomainException("access.setup.done");
        }
        var owner = UserAccount.create(
                UserId.newId(), command.displayName(), Set.of(Role.OWNER), hasher.hash(command.pin()));
        RecoveryCode code = codes.issue(owner);
        users.save(owner);
        Instant now = clock.instant();
        events.record(new AccessEvent(AccessEventKind.RECOVERY_CODE_ISSUED, owner.id(), owner.id(), now));
        events.markSeen(owner.id(), now);
        return new FirstOwner(owner.toActor(), code);
    }
}

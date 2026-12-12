package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.NotActiveOwnerException;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@UseCase
public class IssueRecoveryCodeHandler {

    private final CurrentActor currentActor;
    private final UserAccounts users;
    private final PinHasher pins;
    private final SignInAttempts attempts;
    private final RecoveryCodes codes;
    private final AccessEvents events;
    private final Clock clock;

    IssueRecoveryCodeHandler(
            CurrentActor currentActor,
            UserAccounts users,
            PinHasher pins,
            SignInAttempts attempts,
            RecoveryCodes codes,
            AccessEvents events,
            Clock clock) {
        this.currentActor = currentActor;
        this.users = users;
        this.pins = pins;
        this.attempts = attempts;
        this.codes = codes;
        this.events = events;
        this.clock = clock;
    }

    /**
     * @throws NotSignedInException if someone else than the owner of the request is signed in now, before the PIN is
     *     checked or counted
     */
    public RecoveryCodeIssue handle(IssueRecoveryCode command) {
        Actor actor = currentActor.current();
        if (!actor.userId().equals(command.owner())) {
            throw new NotSignedInException();
        }
        return attempts.serialized(actor.userId(), () -> issue(actor, command));
    }

    private RecoveryCodeIssue issue(Actor actor, IssueRecoveryCode command) {
        if (!actor.has(Role.OWNER)) {
            throw new NotActiveOwnerException();
        }
        UserAccount owner =
                users.find(actor.userId()).filter(UserAccount::isActiveOwner).orElseThrow(NotActiveOwnerException::new);

        Optional<Instant> locked = attempts.lockedUntil(owner.id());
        if (locked.isPresent()) {
            return new RecoveryCodeIssue.Locked(locked.get());
        }
        if (!pins.matches(command.pin(), owner.pinHash())) {
            return attempts.failed(owner.id())
                    .<RecoveryCodeIssue>map(RecoveryCodeIssue.Locked::new)
                    .orElseGet(RecoveryCodeIssue.WrongPin::new);
        }

        RecoveryCode code = codes.issue(owner);
        users.save(owner);
        events.record(new AccessEvent(AccessEventKind.RECOVERY_CODE_ISSUED, owner.id(), owner.id(), clock.instant()));
        attempts.succeeded(owner.id());
        return new RecoveryCodeIssue.Issued(code);
    }
}

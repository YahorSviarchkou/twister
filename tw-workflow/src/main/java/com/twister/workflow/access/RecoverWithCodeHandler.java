package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@UseCase
public class RecoverWithCodeHandler {

    private final UserAccounts users;
    private final PinHasher pins;
    private final SignInAttempts attempts;
    private final RecoveryCodes codes;
    private final AccessEvents events;
    private final Clock clock;

    RecoverWithCodeHandler(
            UserAccounts users,
            PinHasher pins,
            SignInAttempts attempts,
            RecoveryCodes codes,
            AccessEvents events,
            Clock clock) {
        this.users = users;
        this.pins = pins;
        this.attempts = attempts;
        this.codes = codes;
        this.events = events;
        this.clock = clock;
    }

    public RecoveryResult handle(RecoverWithCode command) {
        return attempts.serialized(command.userId(), () -> recover(command));
    }

    private RecoveryResult recover(RecoverWithCode command) {
        UserId id = command.userId();
        Optional<Instant> locked = attempts.lockedUntil(id);
        if (locked.isPresent()) {
            return new RecoveryResult.Locked(locked.get());
        }

        RecoveryCode code = RecoveryCode.parse(command.typedCode());
        Optional<UserAccount> account =
                users.find(id).filter(UserAccount::isActiveOwner).filter(owner -> codes.matches(owner, code));
        if (account.isEmpty()) {
            return attempts.failed(id)
                    .<RecoveryResult>map(RecoveryResult.Locked::new)
                    .orElseGet(RecoveryResult.WrongCode::new);
        }

        UserAccount owner = account.get();
        owner.changePin(pins.hash(command.newPin()));
        RecoveryCode replacement = codes.issue(owner);
        users.save(owner);
        events.record(new AccessEvent(AccessEventKind.RECOVERED_WITH_CODE, id, id, clock.instant()));
        attempts.succeeded(id);
        return new RecoveryResult.Recovered(owner.toActor(), replacement);
    }
}

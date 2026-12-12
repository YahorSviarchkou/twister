package com.twister.workflow.access;

import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Actor;
import com.twister.domain.access.NotActiveOwnerException;
import com.twister.domain.access.Permission;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@UseCase
public class ChangeSignInModeHandler {

    private final CurrentActor currentActor;
    private final AccessPolicy access;
    private final UserAccounts users;
    private final PinHasher pins;
    private final SignInAttempts attempts;
    private final RecoveryCodes codes;
    private final AccessSettingsStore settings;
    private final AccessEvents events;
    private final Clock clock;

    ChangeSignInModeHandler(
            CurrentActor currentActor,
            AccessPolicy access,
            UserAccounts users,
            PinHasher pins,
            SignInAttempts attempts,
            RecoveryCodes codes,
            AccessSettingsStore settings,
            AccessEvents events,
            Clock clock) {
        this.currentActor = currentActor;
        this.access = access;
        this.users = users;
        this.pins = pins;
        this.attempts = attempts;
        this.codes = codes;
        this.settings = settings;
        this.events = events;
        this.clock = clock;
    }

    public ChangeSignInModeResult handle(ChangeSignInMode command) {
        Actor actor = currentActor.current();
        if (!actor.userId().equals(command.owner())) {
            throw new NotSignedInException();
        }
        access.require(actor, Permission.USERS_MANAGE);
        return attempts.serialized(command.owner(), () -> change(command));
    }

    private ChangeSignInModeResult change(ChangeSignInMode command) {
        UserAccount owner = users.find(command.owner())
                .filter(UserAccount::isActiveOwner)
                .orElseThrow(NotActiveOwnerException::new);

        Optional<Instant> locked = attempts.lockedUntil(owner.id());
        if (locked.isPresent()) {
            return new ChangeSignInModeResult.Locked(locked.get());
        }
        if (!pins.matches(command.pin(), owner.pinHash())) {
            return attempts.failed(owner.id())
                    .<ChangeSignInModeResult>map(ChangeSignInModeResult.Locked::new)
                    .orElseGet(ChangeSignInModeResult.WrongPin::new);
        }

        AccessSettings current = settings.load();
        Optional<RecoveryCode> code = Optional.empty();
        if (current.mode() != command.mode()) {
            // Counted here, in the transaction of the switch: a preview the screen showed may be older.
            if (command.mode() == SignInMode.NAME_PICK && !command.confirmedWarning() && othersActive(owner)) {
                throw new DomainException("access.signInMode.warningNotConfirmed");
            }
            settings.save(new AccessSettings(command.mode(), current.version()));
            Instant now = clock.instant();
            // A code the owner never confirmed writing down may be lost: without a PIN to type daily, recovery
            // is the only way back to the owner's PIN.
            if (command.mode() == SignInMode.NAME_PICK && !owner.hasSavedRecoveryCode()) {
                code = Optional.of(codes.issue(owner));
                users.save(owner);
                events.record(new AccessEvent(AccessEventKind.RECOVERY_CODE_ISSUED, owner.id(), owner.id(), now));
            }
            events.record(AccessEvent.signInModeChanged(owner.id(), now, current.mode(), command.mode()));
        }
        attempts.succeeded(owner.id());
        return new ChangeSignInModeResult.Changed(
                command.mode(), code, settings.load().version());
    }

    private boolean othersActive(UserAccount owner) {
        return users.all().stream()
                .anyMatch(account -> account.active() && !account.id().equals(owner.id()));
    }
}

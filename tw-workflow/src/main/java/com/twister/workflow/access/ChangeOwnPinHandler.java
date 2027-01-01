package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ChangeOwnPinHandler {

    private final UserAccounts users;
    private final PinHasher hasher;
    private final CurrentActor actor;
    private final SignInAttempts attempts;

    public ChangeOwnPinHandler(UserAccounts users, PinHasher hasher, CurrentActor actor, SignInAttempts attempts) {
        this.users = users;
        this.hasher = hasher;
        this.actor = actor;
        this.attempts = attempts;
    }

    /**
     * @throws DomainException {@code access.pin.current.wrong} if the current PIN does not match, which counts as at the
     *     sign-in, or {@code access.pin.locked} after too many wrong ones
     */
    public void handle(ChangeOwnPin command) {
        UserId person = actor.current().userId();
        attempts.serialized(person, () -> {
            change(person, command);
            return null;
        });
    }

    private void change(UserId person, ChangeOwnPin command) {
        UserAccount account = users.get(person);
        if (!account.hasPin()) {
            throw new DomainException("access.pin.current.wrong");
        }
        attempts.require(person, hasher.matches(command.current(), account.pinHash()), "access.pin.current.wrong");
        account.changePin(hasher.hash(command.next()));
        users.save(account);
    }
}

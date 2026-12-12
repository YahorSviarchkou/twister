package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ChangeOwnPinHandler {

    private final UserAccounts users;
    private final PinHasher hasher;
    private final CurrentActor actor;

    public ChangeOwnPinHandler(UserAccounts users, PinHasher hasher, CurrentActor actor) {
        this.users = users;
        this.hasher = hasher;
        this.actor = actor;
    }

    /** @throws DomainException {@code access.pin.current.wrong} if the current PIN does not match */
    public void handle(ChangeOwnPin command) {
        UserAccount account = users.get(actor.current().userId());
        if (!account.hasPin() || !hasher.matches(command.current(), account.pinHash())) {
            throw new DomainException("access.pin.current.wrong");
        }
        account.changePin(hasher.hash(command.next()));
        users.save(account);
    }
}

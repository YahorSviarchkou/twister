package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;

@UseCase
public class SetMissingOwnPinHandler {

    private final UserAccounts users;
    private final PinHasher hasher;
    private final CurrentActor actor;

    SetMissingOwnPinHandler(UserAccounts users, PinHasher hasher, CurrentActor actor) {
        this.users = users;
        this.hasher = hasher;
        this.actor = actor;
    }

    /** @throws DomainException {@code access.pin.alreadySet} if the person has a PIN: they change it with the current one */
    public void handle(SetMissingOwnPin command) {
        UserAccount account = users.get(actor.current().userId());
        account.setPin(hasher.hash(command.pin()));
        users.save(account);
    }
}

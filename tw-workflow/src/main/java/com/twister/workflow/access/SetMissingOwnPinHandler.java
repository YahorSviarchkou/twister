package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.NotFoundException;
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

    // TODO(discuss): should owners be told when someone sets a first PIN in name-pick mode (an access event like
    // recoveries)?
    /**
     * @throws DomainException {@code access.pin.alreadySet} if the person has a PIN: they change it with the current one
     * @throws NotFoundException if the account was deactivated while the person was signed in
     */
    public void handle(SetMissingOwnPin command) {
        var userId = actor.current().userId();
        UserAccount account =
                users.find(userId).filter(UserAccount::active).orElseThrow(() -> new NotFoundException("user", userId));
        account.setPin(hasher.hash(command.pin()));
        users.save(account);
    }
}

package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.UseCase;
import java.util.Set;

@UseCase
public class SetUpFirstOwnerHandler {

    private final UserAccounts users;
    private final PinHasher hasher;

    public SetUpFirstOwnerHandler(UserAccounts users, PinHasher hasher) {
        this.users = users;
        this.hasher = hasher;
    }

    /**
     * @return the new owner, signed in at once
     * @throws DomainException {@code access.setup.done} if any account exists, so nobody can add an owner later
     */
    public Actor handle(SetUpFirstOwner command) {
        if (!users.all().isEmpty()) {
            throw new DomainException("access.setup.done");
        }
        var owner = UserAccount.create(
                UserId.newId(), command.displayName(), Set.of(Role.OWNER), hasher.hash(command.pin()));
        users.save(owner);
        return owner.toActor();
    }
}

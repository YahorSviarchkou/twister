package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.OwnerPinRequiredException;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.UseCase;
import java.util.Optional;
import java.util.Set;

@UseCase
public class CreateUserHandler {

    private final UserChanges changes;
    private final PinHasher hasher;
    private final AccessSettingsStore settings;

    CreateUserHandler(UserChanges changes, PinHasher hasher, AccessSettingsStore settings) {
        this.changes = changes;
        this.hasher = hasher;
        this.settings = settings;
    }

    public UserId handle(CreateUser command) {
        Actor manager = changes.manager();
        UserAccount account = command.pin() == null
                ? createWithoutPin(command)
                : UserAccount.create(
                        UserId.newId(), command.displayName(), command.roles(), hasher.hash(command.pin()));
        if (account.roles().contains(Role.OWNER)) {
            changes.confirmAsOwner(manager, command.ownerPin(), account);
        }
        changes.save(
                account,
                false,
                Optional.of(changes.rolesEvent(AccessEventKind.USER_CREATED, account, Set.of(), manager)));
        return account.id();
    }

    private UserAccount createWithoutPin(CreateUser command) {
        if (command.roles() != null && command.roles().contains(Role.OWNER)) {
            throw new OwnerPinRequiredException();
        }
        if (settings.load().mode() == SignInMode.PIN) {
            throw new DomainException("access.pin.required");
        }
        return UserAccount.createWithoutPin(
                UserId.newId(), command.displayName(), command.roles(), hasher.hashRandom());
    }
}

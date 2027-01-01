package com.twister.workflow.access;

import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.shared.UseCase;
import java.util.Optional;
import java.util.Set;

@UseCase
public class UpdateUserHandler {

    private final UserChanges changes;
    private final AccessSettingsStore settings;

    UpdateUserHandler(UserChanges changes, AccessSettingsStore settings) {
        this.changes = changes;
        this.settings = settings;
    }

    /**
     * @throws StaleDataException if the account has changed since the list was read
     * @throws DomainException {@code access.user.pinFirst} for new roles of an account without a PIN in PIN mode
     */
    public void handle(UpdateUser command) {
        changes.change(command.userId(), (manager, account) -> {
            if (account.version() != command.version()) {
                throw new StaleDataException("user", account.id());
            }
            Set<Role> before = account.roles();
            account.update(command.displayName(), command.roles());
            // Owners may correct their own name, but not their own roles. The account is not saved on failure.
            if (!account.roles().equals(before)) {
                UserChanges.requireNotSelf(manager, account);
                if (!account.hasPin() && settings.load().mode() == SignInMode.PIN) {
                    throw new DomainException("access.user.pinFirst");
                }
                if (before.contains(Role.OWNER) != account.roles().contains(Role.OWNER)) {
                    changes.confirmAsOwner(manager, command.ownerPin(), account);
                }
                return Optional.of(changes.rolesEvent(AccessEventKind.USER_ROLES_CHANGED, account, before, manager));
            }
            return Optional.empty();
        });
    }
}

package com.twister.workflow.access;

import com.twister.domain.access.SignInMode;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ReactivateUserHandler {

    private final UserChanges changes;
    private final AccessSettingsStore settings;

    ReactivateUserHandler(UserChanges changes, AccessSettingsStore settings) {
        this.changes = changes;
        this.settings = settings;
    }

    /** @throws DomainException {@code access.user.pinFirst} in PIN mode for an account without a PIN */
    public void handle(ReactivateUser command) {
        changes.change(command.userId(), (manager, account) -> {
            if (!account.hasPin() && settings.load().mode() == SignInMode.PIN) {
                throw new DomainException("access.user.pinFirst");
            }
            account.reactivate();
        });
    }
}

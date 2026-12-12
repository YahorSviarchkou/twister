package com.twister.workflow.access;

import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class SignInByNameHandler {

    private final AccessSettingsStore settings;
    private final UserAccounts users;

    SignInByNameHandler(AccessSettingsStore settings, UserAccounts users) {
        this.settings = settings;
        this.users = users;
    }

    public SignInResult.SignedIn handle(SignInByName command) {
        if (settings.load().mode() != SignInMode.NAME_PICK) {
            throw new DomainException("access.signIn.pinRequired");
        }
        return users.find(command.userId())
                .filter(UserAccount::active)
                .map(SignInResult.SignedIn::from)
                .orElseThrow(() -> new NotFoundException("user", command.userId()));
    }
}

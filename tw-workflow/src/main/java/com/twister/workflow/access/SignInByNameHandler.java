package com.twister.workflow.access;

import com.twister.domain.access.AccessSettings;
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

    public SignInByName.Result handle(SignInByName command) {
        AccessSettings admitted = settings.load();
        if (admitted.mode() != SignInMode.NAME_PICK) {
            throw new DomainException("access.signIn.pinRequired");
        }
        return users.find(command.userId())
                .filter(UserAccount::active)
                .map(account -> new SignInByName.Result(SignInResult.SignedIn.from(account), admitted.version()))
                .orElseThrow(() -> new NotFoundException("user", command.userId()));
    }
}

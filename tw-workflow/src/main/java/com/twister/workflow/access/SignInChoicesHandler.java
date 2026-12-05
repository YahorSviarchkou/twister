package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.UseCase;
import java.util.Comparator;
import java.util.List;

@UseCase
public class SignInChoicesHandler {

    private final UserAccounts users;

    public SignInChoicesHandler(UserAccounts users) {
        this.users = users;
    }

    /** @return the active people, by name */
    public List<UserTile> handle(SignInChoices query) {
        return users.all().stream()
                .filter(UserAccount::active)
                .map(account -> new UserTile(account.id(), account.displayName()))
                .sorted(Comparator.comparing(UserTile::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}

package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.workflow.shared.UseCase;
import java.util.Comparator;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class PeopleWithoutPinHandler {

    private final UserAccounts users;
    private final UserChanges changes;

    PeopleWithoutPinHandler(UserAccounts users, UserChanges changes) {
        this.users = users;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public List<UserSummary> handle(PeopleWithoutPin query) {
        changes.manager();
        return users.all().stream()
                .filter(account -> account.active() && !account.hasPin())
                .sorted(Comparator.comparing(UserAccount::displayName, String.CASE_INSENSITIVE_ORDER))
                .map(account -> new UserSummary(
                        account.id(),
                        account.displayName(),
                        account.roles(),
                        account.active(),
                        account.hasPin(),
                        account.version()))
                .toList();
    }
}

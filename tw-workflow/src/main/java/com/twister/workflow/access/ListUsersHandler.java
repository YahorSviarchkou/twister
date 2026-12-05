package com.twister.workflow.access;

import com.twister.workflow.shared.UseCase;
import java.util.Comparator;
import java.util.List;

@UseCase
public class ListUsersHandler {

    private final UserAccounts users;
    private final UserChanges changes;

    ListUsersHandler(UserAccounts users, UserChanges changes) {
        this.users = users;
        this.changes = changes;
    }

    /** @return everybody, active people first, then by name */
    public List<UserSummary> handle(ListUsers query) {
        changes.manager();
        return users.all().stream()
                .map(account -> new UserSummary(account.id(), account.displayName(), account.roles(), account.active()))
                .sorted(Comparator.comparing(UserSummary::active)
                        .reversed()
                        .thenComparing(UserSummary::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}

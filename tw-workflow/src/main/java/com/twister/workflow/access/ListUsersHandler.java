package com.twister.workflow.access;

import com.twister.workflow.shared.UseCase;
import java.util.Comparator;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ListUsersHandler {

    private final UserAccounts users;
    private final UserChanges changes;

    ListUsersHandler(UserAccounts users, UserChanges changes) {
        this.users = users;
        this.changes = changes;
    }

    /** @return everybody, active people first, then by name */
    @Transactional(readOnly = true)
    public List<UserSummary> handle(ListUsers query) {
        changes.manager();
        return users.all().stream()
                .map(account -> new UserSummary(
                        account.id(),
                        account.displayName(),
                        account.roles(),
                        account.active(),
                        account.hasPin(),
                        account.version()))
                .sorted(Comparator.comparing(UserSummary::active)
                        .reversed()
                        .thenComparing(UserSummary::displayName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}

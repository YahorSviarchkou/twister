package com.twister.workflow.access;

import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.shared.StaleDataException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps snapshots, not objects, so every use case goes through {@link UserAccount#restore} and the version check like
 * it will against the database.
 */
public class InMemoryUserAccounts implements UserAccounts {

    private final Map<UserId, UserAccount.Snapshot> stored = new LinkedHashMap<>();

    @Override
    public Optional<UserAccount> find(UserId id) {
        return Optional.ofNullable(stored.get(id)).map(UserAccount::restore);
    }

    @Override
    public List<UserAccount> all() {
        return stored.values().stream().map(UserAccount::restore).toList();
    }

    @Override
    public void save(UserAccount account) {
        UserAccount.Snapshot current = stored.get(account.id());
        long storedVersion = current == null ? 0 : current.version();
        if (account.version() != storedVersion) {
            throw new StaleDataException("user", account.id());
        }
        UserAccount.Snapshot s = account.snapshot();
        if (s.equals(current)) {
            return;
        }
        stored.put(
                account.id(),
                new UserAccount.Snapshot(
                        s.id(),
                        s.displayName(),
                        s.roles(),
                        s.pinHash(),
                        s.hasPin(),
                        s.active(),
                        storedVersion + 1,
                        s.recoveryCode(),
                        s.recoveryCodeSaved()));
    }
}

package com.twister.persistence.access;

import com.twister.domain.access.PinHash;
import com.twister.domain.access.RecoveryCodeHash;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.persistence.entity.access.UserAccountEntity;
import com.twister.persistence.repository.access.UserAccountJpaRepository;
import com.twister.workflow.access.UserAccounts;
import com.twister.workflow.shared.StaleDataException;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Staff accounts in SQLite, mapped by hand through {@link UserAccount.Snapshot}. The stored {@code version} is the
 * domain version: the check against the loaded account rejects a stale save, and Hibernate's optimistic lock covers a
 * write between that check and the flush.
 */
public class JpaUserAccounts implements UserAccounts {

    private final UserAccountJpaRepository repository;

    public JpaUserAccounts(UserAccountJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UserAccount> find(UserId id) {
        return repository.findById(id.value()).map(JpaUserAccounts::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserAccount> all() {
        return repository.findAll().stream().map(JpaUserAccounts::toDomain).toList();
    }

    // TODO(tw-42): a save that changes nothing (for example reactivating an active person) keeps the stored
    //  version, as Hibernate writes nothing; the in-memory fake increases it. Harmless, but the contract differs.
    @Override
    @Transactional
    public void save(UserAccount account) {
        UserAccount.Snapshot s = account.snapshot();
        Optional<UserAccountEntity> stored = repository.findById(s.id().value());
        long storedVersion = stored.map(UserAccountEntity::getVersion).orElse(0L);
        if (s.version() != storedVersion) {
            throw new StaleDataException("user", s.id());
        }
        UserAccountEntity entity = stored.orElseGet(() -> new UserAccountEntity(s.id().value(), 1));
        entity.setDisplayName(s.displayName());
        entity.setPinHash(s.pinHash().value());
        entity.setPinSet(s.hasPin());
        entity.setRecoveryCodeHash(s.recoveryCode().map(RecoveryCodeHash::value).orElse(null));
        entity.setRecoveryCodeSaved(s.recoveryCodeSaved());
        entity.setActive(s.active());
        entity.setRoles(s.roles());
        try {
            // Flushed now, so that the new version is visible to the next read in the same transaction.
            repository.saveAndFlush(entity);
        } catch (OptimisticLockingFailureException e) {
            throw new StaleDataException("user", s.id());
        }
    }

    private static UserAccount toDomain(UserAccountEntity entity) {
        return UserAccount.restore(new UserAccount.Snapshot(
                new UserId(entity.getId()),
                entity.getDisplayName(),
                entity.getRoles(),
                new PinHash(entity.getPinHash()),
                entity.isPinSet(),
                entity.isActive(),
                entity.getVersion(),
                Optional.ofNullable(entity.getRecoveryCodeHash()).map(RecoveryCodeHash::new),
                entity.isRecoveryCodeSaved()));
    }
}

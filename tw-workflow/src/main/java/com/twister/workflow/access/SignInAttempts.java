package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Wrong PINs and recovery codes per person: five in a row lock that person for a minute (tw-docs/adr/0010). A
 * restart forgets them; the lock slows down guessing at the keypad, it does not protect the database file.
 */
public class SignInAttempts {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK = Duration.ofMinutes(1);

    private final Clock clock;
    private final Map<UserId, Failures> failures = new ConcurrentHashMap<>();
    private final ReentrantLock[] accountLocks = new ReentrantLock[64];

    public SignInAttempts(Clock clock) {
        this.clock = clock;
        Arrays.setAll(accountLocks, index -> new ReentrantLock());
    }

    <T> T serialized(UserId user, Supplier<T> attempt) {
        ReentrantLock lock = accountLocks[Math.floorMod(user.hashCode(), accountLocks.length)];
        lock.lock();
        if (inTransaction()) {
            // The next attempt must see a committed credential change before checking the code again.
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    lock.unlock();
                }
            });
            return attempt.get();
        }
        try {
            return attempt.get();
        } finally {
            lock.unlock();
        }
    }

    /** Until when the person cannot sign in, if they are locked now. */
    public Optional<Instant> lockedUntil(UserId user) {
        Failures current = failures.get(user);
        Instant now = clock.instant();
        return current == null || current.lockedUntil() == null || !now.isBefore(current.lockedUntil())
                ? Optional.empty()
                : Optional.of(current.lockedUntil());
    }

    /**
     * Counts a wrong credential.
     *
     * @return until when the person is locked, if this failure locked them
     */
    public Optional<Instant> failed(UserId user) {
        Instant now = clock.instant();
        Failures updated = failures.compute(user, (id, current) -> {
            // A lock that has run out starts a new count.
            int count = current == null || current.lockedUntil() != null ? 1 : current.count() + 1;
            return count >= MAX_FAILURES ? new Failures(count, now.plus(LOCK)) : new Failures(count, null);
        });
        return Optional.ofNullable(updated.lockedUntil());
    }

    /**
     * Counts one check of the person's own PIN inside the app: a wrong one counts as at the sign-in, and nothing is
     * accepted while the person is locked.
     *
     * @throws DomainException {@code access.pin.locked}, or {@code wrongKey} for a wrong PIN that did not lock yet
     */
    void require(UserId user, boolean matches, String wrongKey) {
        if (lockedUntil(user).isPresent()) {
            throw new DomainException("access.pin.locked");
        }
        if (!matches) {
            throw new DomainException(failed(user).isPresent() ? "access.pin.locked" : wrongKey);
        }
        succeeded(user);
    }

    /** Forgets failed attempts once a successful credential check completes. */
    public void succeeded(UserId user) {
        if (inTransaction()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    failures.remove(user);
                }
            });
        } else {
            failures.remove(user);
        }
    }

    private static boolean inTransaction() {
        return TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive();
    }

    private record Failures(int count, Instant lockedUntil) {}
}

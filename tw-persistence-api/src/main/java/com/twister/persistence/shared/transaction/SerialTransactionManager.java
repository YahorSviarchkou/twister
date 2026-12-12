package com.twister.persistence.shared.transaction;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Runs the read-write transactions of this process one at a time. SQLite has a single writer, and in WAL mode a
 * deferred transaction that read before another connection committed fails its first write at once with {@code
 * SQLITE_BUSY_SNAPSHOT}, which {@code busy_timeout} does not cover. A fair lock taken before the transaction begins
 * and released after it ends keeps such transactions from overlapping; JPA and {@code JdbcClient} adapters share the
 * transaction of the manager this one wraps, so they share the lock too.
 *
 * <p>Read-only transactions skip the lock: in WAL mode readers neither block the writer nor wait for it. A transaction
 * that joins an outer one, or begins while this thread already holds the lock, does not take it again. The lock only
 * covers this process: another program on the same file still meets {@code busy_timeout}.
 *
 * <p>What the lock relies on, with no caller today that breaks it:
 *
 * <ul>
 *   <li>one transaction manager per database file, so that every transaction on it passes this lock;
 *   <li>no {@code REQUIRES_NEW} or {@code NOT_SUPPORTED} code that writes while a read-write transaction of the same
 *       thread is suspended: it would wait for the suspended one's SQLite write lock until {@code busy_timeout};
 *   <li>completion callbacks, such as {@code AFTER_COMMIT} listeners, run while the lock is still held, so they must
 *       not wait for a write on another thread.
 * </ul>
 */
public class SerialTransactionManager implements PlatformTransactionManager {

    private final PlatformTransactionManager target;
    private final Duration timeout;
    private final ReentrantLock lock = new ReentrantLock(true);
    // The transaction that took the lock on this thread; the lock is released when it ends.
    private final ThreadLocal<TransactionStatus> lockedBy = new ThreadLocal<>();

    public SerialTransactionManager(PlatformTransactionManager target, Duration timeout) {
        this.target = target;
        this.timeout = timeout;
    }

    /**
     * @throws DatabaseBusyException if another read-write transaction did not end within the timeout
     */
    @Override
    public TransactionStatus getTransaction(TransactionDefinition definition) throws TransactionException {
        TransactionDefinition effective = definition != null ? definition : TransactionDefinition.withDefaults();
        if (!needsLock(effective)) {
            return target.getTransaction(definition);
        }
        acquire();
        try {
            TransactionStatus status = target.getTransaction(definition);
            lockedBy.set(status);
            return status;
        } catch (RuntimeException | Error e) {
            lock.unlock();
            throw e;
        }
    }

    /** Whether a read-write transaction is waiting for the lock; for tests and diagnostics. */
    public boolean hasWaitingTransactions() {
        return lock.hasQueuedThreads();
    }

    @Override
    public void commit(TransactionStatus status) throws TransactionException {
        try {
            target.commit(status);
        } finally {
            release(status);
        }
    }

    @Override
    public void rollback(TransactionStatus status) throws TransactionException {
        try {
            target.rollback(status);
        } finally {
            release(status);
        }
    }

    // A transaction that joins one this thread began without the lock stays unlocked: taking the lock in the middle
    // would not protect what was already read. A read-write one cannot join a read-only one: the configuration turns
    // on validateExistingTransaction.
    private boolean needsLock(TransactionDefinition definition) {
        boolean begins = switch (definition.getPropagationBehavior()) {
            case TransactionDefinition.PROPAGATION_REQUIRES_NEW -> true;
            case TransactionDefinition.PROPAGATION_REQUIRED, TransactionDefinition.PROPAGATION_NESTED ->
                !TransactionSynchronizationManager.isActualTransactionActive();
            default -> false;
        };
        return begins && !definition.isReadOnly() && !lock.isHeldByCurrentThread();
    }

    private void acquire() {
        try {
            if (!lock.tryLock(timeout.toNanos(), TimeUnit.NANOSECONDS)) {
                throw new DatabaseBusyException();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CannotCreateTransactionException("Interrupted while waiting for the database", e);
        }
    }

    private void release(TransactionStatus status) {
        if (lockedBy.get() == status) {
            lockedBy.remove();
            lock.unlock();
        }
    }
}

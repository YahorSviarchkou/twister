package com.twister.persistence.shared.transaction;

import com.twister.domain.shared.DomainException;

/**
 * Another read-write transaction held the database for longer than {@code twister.transactions.lock-timeout}. A
 * {@link DomainException}, like a stale save, so that screens show its message and the person can try again.
 */
public class DatabaseBusyException extends DomainException {

    public DatabaseBusyException() {
        super("database.busy");
    }
}

package com.twister.workflow.shared;

import com.twister.domain.shared.DomainException;

/**
 * Someone else saved the same data first (optimistic locking): the use case must start again from fresh data. The
 * message key is {@code <what>.stale}.
 */
public class StaleDataException extends DomainException {

    /**
     * @param what the kind of thing, for example {@code order}
     */
    public StaleDataException(String what, Object id) {
        super(what + ".stale", id);
    }
}

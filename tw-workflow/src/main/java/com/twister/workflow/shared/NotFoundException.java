package com.twister.workflow.shared;

import com.twister.domain.shared.DomainException;

/** A use case refers to something that does not exist; the message key is {@code <what>.notFound}. */
public class NotFoundException extends DomainException {

    /**
     * @param what the kind of thing, for example {@code order}
     */
    public NotFoundException(String what, Object id) {
        super(what + ".notFound", id);
    }
}

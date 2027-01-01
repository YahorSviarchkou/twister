package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;

/**
 * A person left the workshop: they cannot sign in any more, and histories keep their name.
 *
 * @param ownerPin the PIN of the signed-in owner; asked for only when the person is an owner, {@code null} if not
 */
public record DeactivateUser(UserId userId, Pin ownerPin) {

    /** Deactivates a person who is not an owner. */
    public DeactivateUser(UserId userId) {
        this(userId, null);
    }
}

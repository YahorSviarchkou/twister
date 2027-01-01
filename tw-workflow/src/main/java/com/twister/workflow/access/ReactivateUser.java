package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;

/**
 * A person came back to the workshop and signs in with their old PIN.
 *
 * @param ownerPin the PIN of the signed-in owner; asked for only when the person is an owner, {@code null} if not
 */
public record ReactivateUser(UserId userId, Pin ownerPin) {

    /** Reactivates a person who is not an owner. */
    public ReactivateUser(UserId userId) {
        this(userId, null);
    }
}

package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;

/**
 * The owner gives a person who forgot their PIN a new one.
 *
 * @param ownerPin the PIN of the signed-in owner; asked for only when the person is an owner, {@code null} if not
 */
public record ResetPin(UserId userId, Pin pin, Pin ownerPin) {

    /** Resets the PIN of a person who is not an owner. */
    public ResetPin(UserId userId, Pin pin) {
        this(userId, pin, null);
    }
}

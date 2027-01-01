package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import java.util.Set;

/**
 * The owner adds a person. The PIN may be null for non-owners in name-pick mode.
 *
 * @param ownerPin the PIN of the signed-in owner; asked for only when the new person is an owner, {@code null} if not
 */
public record CreateUser(String displayName, Set<Role> roles, Pin pin, Pin ownerPin) {

    /** Adds a person who is not an owner. */
    public CreateUser(String displayName, Set<Role> roles, Pin pin) {
        this(displayName, roles, pin, null);
    }
}

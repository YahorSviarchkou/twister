package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import java.util.Set;

/**
 * The owner corrects a person's name or changes their roles; the new roles apply at their next sign-in.
 *
 * @param ownerPin the PIN of the signed-in owner; asked for only when the owner role is given or taken, {@code null} if not
 */
public record UpdateUser(UserId userId, String displayName, Set<Role> roles, Pin ownerPin) {

    /** A change that neither gives nor takes the owner role. */
    public UpdateUser(UserId userId, String displayName, Set<Role> roles) {
        this(userId, displayName, roles, null);
    }
}

package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import java.util.Set;

/**
 * The owner corrects a person's name or changes their roles; the new roles apply at their next sign-in.
 *
 * @param version the account's version in the list the change was made from: the command carries all the roles, so from an
 *     outdated list it would bring old ones back
 * @param ownerPin the PIN of the signed-in owner; asked for only when the owner role is given or taken, {@code null} if not
 */
public record UpdateUser(UserId userId, long version, String displayName, Set<Role> roles, Pin ownerPin) {

    /** A change that neither gives nor takes the owner role. */
    public UpdateUser(UserId userId, long version, String displayName, Set<Role> roles) {
        this(userId, version, displayName, roles, null);
    }
}

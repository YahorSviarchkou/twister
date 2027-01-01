package com.twister.workflow.access;

import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import java.util.Set;

/**
 * A row of the staff list.
 *
 * @param version the version of the account it was read from, which {@link UpdateUser} sends back
 */
public record UserSummary(
        UserId userId, String displayName, Set<Role> roles, boolean active, boolean hasPin, long version) {

    public UserSummary {
        roles = Set.copyOf(roles);
    }
}

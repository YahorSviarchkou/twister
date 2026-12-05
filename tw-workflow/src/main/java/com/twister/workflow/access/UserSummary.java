package com.twister.workflow.access;

import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import java.util.Set;

/** A row of the staff list. */
public record UserSummary(UserId userId, String displayName, Set<Role> roles, boolean active) {

    public UserSummary {
        roles = Set.copyOf(roles);
    }
}

package com.twister.domain.access;

/**
 * What a staff member does in the workshop. Roles are fixed; a person can hold several and gets the permissions of
 * all of them (tw-docs/adr/0010). Shown through {@code access.role.<NAME>}.
 */
public enum Role {
    OWNER,
    FRONT_DESK,
    MECHANIC
}

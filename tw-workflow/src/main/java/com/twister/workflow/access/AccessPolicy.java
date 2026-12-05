package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;

/** Decides what a staff member may do (tw-docs/adr/0010). Use cases ask it before they read or change anything. */
public interface AccessPolicy {

    /** Whether the actor may take actions that need the permission. */
    boolean allows(Actor actor, Permission permission);

    /**
     * Stops the use case unless the actor has the permission.
     *
     * @throws AccessDeniedException if the actor lacks it
     */
    default void require(Actor actor, Permission permission) {
        if (!allows(actor, permission)) {
            throw new AccessDeniedException(permission);
        }
    }
}

package com.twister.workflow.access;

import com.twister.domain.access.Permission;
import com.twister.domain.shared.DomainException;

/** The signed-in staff member may not take this action; nothing was changed. */
public class AccessDeniedException extends DomainException {

    private final Permission permission;

    public AccessDeniedException(Permission permission) {
        super("access.denied", permission);
        this.permission = permission;
    }

    public Permission permission() {
        return permission;
    }
}

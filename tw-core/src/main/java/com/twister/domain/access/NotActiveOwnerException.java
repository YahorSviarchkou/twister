package com.twister.domain.access;

import com.twister.domain.shared.DomainException;

public class NotActiveOwnerException extends DomainException {

    public NotActiveOwnerException() {
        super("access.recovery.notOwner");
    }
}

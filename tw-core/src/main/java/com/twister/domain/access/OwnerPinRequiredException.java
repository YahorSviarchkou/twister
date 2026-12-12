package com.twister.domain.access;

import com.twister.domain.shared.DomainException;

public class OwnerPinRequiredException extends DomainException {

    public OwnerPinRequiredException() {
        super("access.owner.pinRequired");
    }
}

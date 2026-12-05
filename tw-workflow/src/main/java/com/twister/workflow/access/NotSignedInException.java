package com.twister.workflow.access;

import com.twister.domain.shared.DomainException;

/** A use case ran while nobody was signed in, for example after the app locked itself. */
public class NotSignedInException extends DomainException {

    public NotSignedInException() {
        super("access.notSignedIn");
    }
}

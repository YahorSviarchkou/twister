package com.twister.domain.shared.fsm;

import com.twister.domain.shared.DomainException;

/** The transition exists, but a guard blocks it now; {@link #reason()} is the i18n key of why. */
public class GuardViolationException extends DomainException {

    private final transient Enum<?> action;

    public GuardViolationException(Enum<?> action, String reason) {
        super(reason, action);
        this.action = action;
    }

    public String reason() {
        return messageKey();
    }

    public Enum<?> action() {
        return action;
    }
}

package com.twister.domain.shared.fsm;

import com.twister.domain.shared.DomainException;

/** The transition table has no such action for the current state. */
public class IllegalTransitionException extends DomainException {

    private final transient Enum<?> from;
    private final transient Enum<?> action;

    public IllegalTransitionException(Enum<?> from, Enum<?> action) {
        super("transition.illegal", from, action);
        this.from = from;
        this.action = action;
    }

    public Enum<?> from() {
        return from;
    }

    public Enum<?> action() {
        return action;
    }
}

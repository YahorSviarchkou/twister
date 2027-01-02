package com.twister.workflow.stock;

import com.twister.domain.shared.DomainException;

/** The owner entered a new count over a number that a repair has changed meanwhile. */
public class StaleStockException extends DomainException {

    private final int current;

    StaleStockException(int current) {
        super("spare.quantity.stale", current);
        this.current = current;
    }

    /** The stock now, to be sent as seen with the next try. */
    public int current() {
        return current;
    }
}

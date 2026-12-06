package com.twister.workflow.stock;

import com.twister.domain.reference.Reference;

/** A spare type or brand to pick for a spare. */
public record SpareChoice(long id, String name) {

    /** {@code null} for no reference. */
    static SpareChoice of(Reference reference) {
        return reference == null ? null : new SpareChoice(reference.getId(), reference.getName());
    }
}

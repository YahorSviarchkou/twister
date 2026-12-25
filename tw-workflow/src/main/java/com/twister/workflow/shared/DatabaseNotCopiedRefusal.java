package com.twister.workflow.shared;

/**
 * How the assembly refuses to start when a migration has no copy to go back to; the counterpart of
 * {@link NewerDatabaseRefusal}. Without such a bean the {@link DatabaseNotCopiedException} itself is thrown.
 */
@FunctionalInterface
public interface DatabaseNotCopiedRefusal {

    /** The exception that stops the start, typically with {@code failure} as its cause. */
    RuntimeException refuse(DatabaseNotCopiedException failure);
}

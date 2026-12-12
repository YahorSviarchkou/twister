package com.twister.workflow.shared;

/**
 * How the assembly refuses to start on a database from a newer version (tw-docs/adr/0009). The persistence adapter
 * throws what it returns while the context starts, so that an assembly can turn the refusal into its own, translated
 * one; without such a bean the {@link NewerDatabaseException} itself is thrown.
 */
@FunctionalInterface
public interface NewerDatabaseRefusal {

    /** The exception that stops the start, typically with {@code newer} as its cause. */
    RuntimeException refuse(NewerDatabaseException newer);
}

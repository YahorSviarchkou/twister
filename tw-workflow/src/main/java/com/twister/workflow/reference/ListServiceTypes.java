package com.twister.workflow.reference;

/**
 * Anyone at the desk looks up a service and its price.
 *
 * @param query words that each occur in the name or description, ignoring case; blank lists the whole price list
 * @param withRetired whether services no longer offered are listed too
 */
public record ListServiceTypes(String query, boolean withRetired) {

    /** Only what the workshop offers. */
    public ListServiceTypes(String query) {
        this(query, false);
    }
}

package com.twister.workflow.stock;

/**
 * Anyone at the desk looks up a spare, its price and how many are in stock.
 *
 * @param query words that each occur in the name, type, brand, model or SKU, ignoring case, so {@code shimano chain}
 *     finds the Shimano chains; blank lists every spare
 * @param withRetired whether spares no longer offered are listed too
 */
public record ListSpares(String query, boolean withRetired) {

    /** Only what the workshop offers. */
    public ListSpares(String query) {
        this(query, false);
    }
}

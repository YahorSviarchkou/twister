package com.twister.workflow.customer;

/**
 * Staff look through every customer a page at a time, the most recent first, when they search for nobody in
 * particular.
 *
 * @param offset how many of the most recent customers to skip
 * @param limit the most customers on the page
 */
public record ListCustomers(int offset, int limit) {

    public ListCustomers {
        if (offset < 0) {
            throw new IllegalArgumentException("offset must not be negative: " + offset);
        }
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
    }
}

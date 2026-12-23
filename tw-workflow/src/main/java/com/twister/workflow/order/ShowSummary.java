package com.twister.workflow.order;

/**
 * Staff look at the workshop's order summary.
 *
 * @param limit the most rows in each list, positive
 */
public record ShowSummary(int limit) {

    public ShowSummary {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
    }
}

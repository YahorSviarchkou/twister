package com.twister.workflow.customer;

/**
 * The front desk looks for a customer at intake, by phone or by name.
 *
 * @param query a phone fragment if it has any digit, compared by digits only, so {@code +375 29 123} finds {@code
 *     +375291234567}; otherwise words that each occur in the surname, name or patronymic. Blank finds nobody.
 * @param limit the most customers to return
 */
public record FindCustomers(String query, int limit) {

    public FindCustomers {
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
    }
}

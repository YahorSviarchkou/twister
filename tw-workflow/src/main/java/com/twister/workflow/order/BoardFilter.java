package com.twister.workflow.order;

import com.twister.domain.order.OrderStatus;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

/**
 * What the board asks {@link OrderQueries} for; {@code null} fields do not filter.
 *
 * <p>The number and the phone are one condition, because the front desk types both into the same field: when {@code
 * numberSequence} or {@code phoneDigits} is set, an order matches if its number has that sequence (and that year, if
 * {@code numberYear} is set) or its customer's phone contains those digits.
 *
 * @param statuses the statuses to show; empty shows every status
 * @param nameWords words that each occur in the customer's surname, name or patronymic, ignoring case
 * @param phoneDigits digits that occur in the customer's phone, which keeps only digits and a leading {@code +}
 * @param today the workshop's calendar day, which decides which orders are overdue
 * @param limit the most rows to return
 * @param offset how many rows to skip, for the next page
 */
public record BoardFilter(
        Set<OrderStatus> statuses,
        String nameWords,
        Integer numberYear,
        Integer numberSequence,
        String phoneDigits,
        LocalDate today,
        int limit,
        int offset) {

    public BoardFilter {
        statuses = statuses == null ? Set.of() : Set.copyOf(statuses);
        Objects.requireNonNull(today, "today");
        if (limit < 1) {
            throw new IllegalArgumentException("limit must be positive: " + limit);
        }
        if (offset < 0) {
            throw new IllegalArgumentException("offset must not be negative: " + offset);
        }
    }

    /** Every order, the first {@code limit} of them. */
    public static BoardFilter all(LocalDate today, int limit) {
        return new BoardFilter(Set.of(), null, null, null, null, today, limit, 0);
    }
}

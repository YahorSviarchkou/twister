package com.twister.workflow.order;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.SubjectId;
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
 * <p>Overdue orders come first, then by due date. When only ready orders are asked for, the one that has waited longest to
 * be collected comes first.
 *
 * @param statuses the statuses to show; empty shows every status
 * @param nameWords words that each occur in the customer's surname, name or patronymic, ignoring case
 * @param phoneDigits digits that occur in the customer's phone, which keeps only digits and a leading {@code +}
 * @param today the workshop's calendar day, which decides which orders are overdue
 * @param limit the most rows to return
 * @param offset how many rows to skip, for the next page
 * @param customer only the orders of this customer
 * @param subject only the orders opened for this subject
 * @param due only orders with unfinished work and a matching due date
 * @param owed only handed-over orders the customer still owes money for
 */
public record BoardFilter(
        Set<OrderStatus> statuses,
        String nameWords,
        Integer numberYear,
        Integer numberSequence,
        String phoneDigits,
        LocalDate today,
        int limit,
        int offset,
        CustomerId customer,
        SubjectId subject,
        DueFilter due,
        boolean owed) {

    /** Whether only orders waiting to be collected are asked for. */
    public boolean onlyReady() {
        return statuses.equals(Set.of(OrderStatus.READY));
    }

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

    public BoardFilter(
            Set<OrderStatus> statuses,
            String nameWords,
            Integer numberYear,
            Integer numberSequence,
            String phoneDigits,
            LocalDate today,
            int limit,
            int offset,
            CustomerId customer,
            SubjectId subject) {
        this(
                statuses,
                nameWords,
                numberYear,
                numberSequence,
                phoneDigits,
                today,
                limit,
                offset,
                customer,
                subject,
                null,
                false);
    }

    /** Orders of any customer and subject. */
    public BoardFilter(
            Set<OrderStatus> statuses,
            String nameWords,
            Integer numberYear,
            Integer numberSequence,
            String phoneDigits,
            LocalDate today,
            int limit,
            int offset) {
        this(
                statuses,
                nameWords,
                numberYear,
                numberSequence,
                phoneDigits,
                today,
                limit,
                offset,
                null,
                null,
                null,
                false);
    }

    /** Orders of any customer and subject, with optional due date and debt filters. */
    public BoardFilter(
            Set<OrderStatus> statuses,
            String nameWords,
            Integer numberYear,
            Integer numberSequence,
            String phoneDigits,
            LocalDate today,
            int limit,
            int offset,
            DueFilter due,
            boolean owed) {
        this(statuses, nameWords, numberYear, numberSequence, phoneDigits, today, limit, offset, null, null, due, owed);
    }

    /** Every order, the first {@code limit} of them. */
    public static BoardFilter all(LocalDate today, int limit) {
        return new BoardFilter(Set.of(), null, null, null, null, today, limit, 0);
    }

    /** Every order of the customer, in any status. */
    public static BoardFilter ofCustomer(CustomerId customer, LocalDate today) {
        return new BoardFilter(
                Set.of(), null, null, null, null, today, Integer.MAX_VALUE, 0, Objects.requireNonNull(customer), null);
    }

    /** Every order opened for the subject, in any status. */
    public static BoardFilter ofSubject(SubjectId subject, LocalDate today) {
        return new BoardFilter(
                Set.of(), null, null, null, null, today, Integer.MAX_VALUE, 0, null, Objects.requireNonNull(subject));
    }
}

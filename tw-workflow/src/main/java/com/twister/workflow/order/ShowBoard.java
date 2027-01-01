package com.twister.workflow.order;

import com.twister.domain.order.OrderStatus;
import java.util.Set;

/**
 * Staff look at the order board, possibly narrowed down.
 *
 * @param statuses the statuses to show; empty or {@code null} shows every status
 * @param text blank shows every order. A number such as {@code 2026-0012} finds that order. Digits with spaces,
 *     dashes, brackets or a leading {@code +} are a phone fragment compared by digits; plain digits such as {@code 12}
 *     are also the sequence of an order number in any year. Anything with a letter is words that each occur in the
 *     customer's surname, name or patronymic.
 * @param limit the most rows to return, positive
 * @param offset how many rows to skip, for the next page; not negative
 * @param due only orders with unfinished work and a matching due date; {@code null} shows any due date
 * @param owed only handed-over orders the customer still owes money for
 */
// TODO(tw-63): plain digits also match phones, so "12" lists order 12 among every customer whose phone contains 12;
//  should a number match rank first, or should short digit strings search numbers only?
public record ShowBoard(Set<OrderStatus> statuses, String text, int limit, int offset, DueFilter due, boolean owed) {

    public ShowBoard(Set<OrderStatus> statuses, String text, int limit, int offset) {
        this(statuses, text, limit, offset, null, false);
    }
}

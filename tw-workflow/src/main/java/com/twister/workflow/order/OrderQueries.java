package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import java.time.LocalDate;
import java.util.Optional;

/**
 * The read side of orders: flat views for the board and the order card, never aggregates. Changes go through
 * {@link OrderRepository} and the use cases.
 *
 * <p>Orders know their subject only by id (tw-docs/adr/0005), so the views leave the subject name {@code null}, and
 * the card's actions empty: the use cases add the name through {@link SubjectNames} and the actions from the
 * aggregate's rules.
 */
public interface OrderQueries {

    /**
     * The orders matching the filter: overdue ones first, then by due date, then by number.
     *
     * @return at most {@link BoardFilter#limit()} rows after skipping {@link BoardFilter#offset()}, and the number of
     *     all matching orders
     */
    Board board(BoardFilter filter);

    /**
     * Everything the order card shows about one order, if it exists.
     *
     * @param today the workshop's calendar day, for the overdue flag
     */
    Optional<OrderCard> details(OrderId id, LocalDate today);
}

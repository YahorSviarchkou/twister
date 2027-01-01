package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderId;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class FindOrderHandler {

    private final OrderQueries queries;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public FindOrderHandler(OrderQueries queries, CurrentActor actor, AccessPolicy access, Clock clock) {
        this.queries = queries;
        this.actor = actor;
        this.access = access;
        this.clock = clock;
    }

    /**
     * @return the order with this number in any status; empty when there is none, and for a text that is no whole number
     *     of an order
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view orders
     */
    @Transactional(readOnly = true)
    public Optional<OrderId> handle(FindOrder command) {
        access.require(actor.current(), Permission.ORDER_VIEW);
        String text = command.number() == null ? "" : command.number().strip();
        Matcher number = ShowBoardHandler.NUMBER.matcher(text);
        if (!number.matches()) {
            return Optional.empty();
        }
        var filter = new BoardFilter(
                Set.of(),
                null,
                Integer.valueOf(number.group(1)),
                Integer.valueOf(number.group(2)),
                null,
                LocalDate.now(clock),
                1,
                0);
        return queries.board(filter).rows().stream().map(BoardRow::id).findFirst();
    }
}

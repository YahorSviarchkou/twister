package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderStatus;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ShowSummaryHandler {

    private final OrderQueries queries;
    private final SubjectNames subjects;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public ShowSummaryHandler(
            OrderQueries queries, SubjectNames subjects, CurrentActor actor, AccessPolicy access, Clock clock) {
        this.queries = queries;
        this.subjects = subjects;
        this.actor = actor;
        this.access = access;
        this.clock = clock;
    }

    /**
     * The workshop's order counts and the first page of each list, with subjects named.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view orders
     */
    @Transactional(readOnly = true)
    public Summary handle(ShowSummary command) {
        access.require(actor.current(), Permission.ORDER_VIEW);
        LocalDate today = LocalDate.now(clock);
        OrderCounts counts = queries.counts(today);
        List<BoardRow> due = queries.board(new BoardFilter(
                        Set.of(), null, null, null, null, today, command.limit(), 0, DueFilter.TODAY_OR_OVERDUE, false))
                .rows();
        List<BoardRow> waiting = queries.board(new BoardFilter(
                        Set.of(OrderStatus.WAITING_FOR_PARTS), null, null, null, null, today, command.limit(), 0))
                .rows();
        BoardRowNames names = new BoardRowNames(subjects, Stream.concat(due.stream(), waiting.stream()));
        return new Summary(today, counts, names.fill(due), names.fill(waiting));
    }
}

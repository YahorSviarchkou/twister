package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.SubjectId;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ShowCustomerOrdersHandler {

    /** The latest acceptance first; the higher number first among orders accepted at the same moment. */
    public static final Comparator<BoardRow> NEWEST_FIRST = Comparator.comparing(BoardRow::acceptedAt)
            .thenComparing(row -> row.number().year())
            .thenComparing(row -> row.number().sequence())
            .reversed();

    private final OrderQueries queries;
    private final SubjectNames subjects;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public ShowCustomerOrdersHandler(
            OrderQueries queries, SubjectNames subjects, CurrentActor actor, AccessPolicy access, Clock clock) {
        this.queries = queries;
        this.subjects = subjects;
        this.actor = actor;
        this.access = access;
        this.clock = clock;
    }

    /**
     * Every order of the customer in any status, newest first, with the subjects named. A customer without orders, or
     * one that does not exist, has none.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view orders
     */
    @Transactional(readOnly = true)
    public List<BoardRow> handle(ShowCustomerOrders query) {
        access.require(actor.current(), Permission.ORDER_VIEW);
        List<BoardRow> rows = queries.board(BoardFilter.ofCustomer(query.customer(), LocalDate.now(clock)))
                .rows();
        Map<SubjectId, String> names =
                subjects.namesOf(rows.stream().map(BoardRow::subjectId).collect(Collectors.toSet()));
        return rows.stream()
                .sorted(NEWEST_FIRST)
                .map(row -> row.withSubjectName(names.get(row.subjectId())))
                .toList();
    }
}

package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.RepairOrder;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class OpenOrderHandler {

    private final OrderQueries queries;
    private final OrderRepository orders;
    private final SubjectNames subjects;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public OpenOrderHandler(
            OrderQueries queries,
            OrderRepository orders,
            SubjectNames subjects,
            CurrentActor actor,
            AccessPolicy access,
            Clock clock) {
        this.queries = queries;
        this.orders = orders;
        this.subjects = subjects;
        this.actor = actor;
        this.access = access;
        this.clock = clock;
    }

    /**
     * The card with the subject named and the actions the aggregate allows now. The actions come from the aggregate
     * itself, so the card never offers what the order would refuse.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view orders
     * @throws NotFoundException if there is no such order
     */
    @Transactional(readOnly = true)
    public OrderCard handle(OpenOrder command) {
        access.require(actor.current(), Permission.ORDER_VIEW);
        OrderId id = command.orderId();
        OrderCard card =
                queries.details(id, LocalDate.now(clock)).orElseThrow(() -> new NotFoundException("order", id));
        RepairOrder order = orders.get(id);
        String subject = subjects.namesOf(Set.of(order.subjectId())).get(order.subjectId());
        return card.withSubjectName(subject).withActions(order.availableActions(), order::availableActions);
    }
}

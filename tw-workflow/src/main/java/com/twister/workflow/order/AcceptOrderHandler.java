package com.twister.workflow.order;

import com.twister.domain.access.UserId;
import com.twister.domain.order.RepairOrder;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.DomainEventPublisher;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.Year;

@UseCase
public class AcceptOrderHandler {

    private final OrderRepository orders;
    private final DomainEventPublisher events;
    private final CurrentActor actor;
    private final Clock clock;

    public AcceptOrderHandler(OrderRepository orders, DomainEventPublisher events, CurrentActor actor, Clock clock) {
        this.orders = orders;
        this.events = events;
        this.actor = actor;
        this.clock = clock;
    }

    // TODO(discuss): the customer and the vehicle are not checked to exist: their ids are still Long in storage while
    //  the order refers to them by UUID (ADR 0009).
    public AcceptedOrder handle(AcceptOrder command) {
        UserId by = actor.current().userId();
        Instant at = clock.instant();
        var order = RepairOrder.accept(
                orders.nextNumber(Year.now(clock)),
                command.customerId(),
                command.subjectId(),
                command.complaint(),
                by,
                at);
        orders.save(order);
        events.publish(order.pullEvents());
        return new AcceptedOrder(order.id(), order.number());
    }
}

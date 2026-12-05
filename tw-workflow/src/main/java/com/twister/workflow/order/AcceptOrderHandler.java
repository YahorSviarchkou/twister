package com.twister.workflow.order;

import com.twister.domain.access.UserId;
import com.twister.domain.order.RepairOrder;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.DomainEventPublisher;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.Year;

@UseCase
public class AcceptOrderHandler {

    private final OrderRepository orders;
    private final CustomerDao customers;
    private final OrderSubjects subjects;
    private final DomainEventPublisher events;
    private final CurrentActor actor;
    private final Clock clock;

    public AcceptOrderHandler(
            OrderRepository orders,
            CustomerDao customers,
            OrderSubjects subjects,
            DomainEventPublisher events,
            CurrentActor actor,
            Clock clock) {
        this.orders = orders;
        this.customers = customers;
        this.subjects = subjects;
        this.events = events;
        this.actor = actor;
        this.clock = clock;
    }

    /**
     * Opens the order for a registered customer and subject.
     *
     * @throws NotFoundException if either is not registered; no order number is used up then
     */
    public AcceptedOrder handle(AcceptOrder command) {
        if (customers.findById(command.customerId()).isEmpty()) {
            throw new NotFoundException("customer", command.customerId());
        }
        if (!subjects.exists(command.subjectId())) {
            throw new NotFoundException("subject", command.subjectId());
        }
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

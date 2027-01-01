package com.twister.workflow.order;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.access.UserId;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.DomainEventPublisher;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;

@UseCase
public class AcceptOrderHandler {

    private final OrderRepository orders;
    private final CustomerDao customers;
    private final OrderSubjects subjects;
    private final DomainEventPublisher events;
    private final CurrentActor actor;
    private final Clock clock;
    private final AccessPolicy access;

    public AcceptOrderHandler(
            OrderRepository orders,
            CustomerDao customers,
            OrderSubjects subjects,
            DomainEventPublisher events,
            CurrentActor actor,
            Clock clock,
            AccessPolicy access) {
        this.orders = orders;
        this.customers = customers;
        this.subjects = subjects;
        this.events = events;
        this.actor = actor;
        this.clock = clock;
        this.access = access;
    }

    /**
     * Opens the order for a registered customer and subject.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not accept orders
     * @throws NotFoundException if either is not registered; no order number is used up then
     * @throws DomainException if the subject belongs to another customer; no order number is used up either
     */
    public AcceptedOrder handle(AcceptOrder command) {
        Actor current = actor.current();
        access.require(current, Permission.ORDER_ACCEPT);
        if (customers.findById(command.customerId()).isEmpty()) {
            throw new NotFoundException("customer", command.customerId());
        }
        if (!subjects.exists(command.subjectId())) {
            throw new NotFoundException("subject", command.subjectId());
        }
        if (!subjects.belongsTo(command.subjectId(), command.customerId())) {
            throw new DomainException("order.subject.otherCustomer");
        }
        UserId by = current.userId();
        Instant at = clock.instant();
        LocalDate today = LocalDate.ofInstant(at, clock.getZone());
        var order = RepairOrder.accept(
                orders.nextNumber(Year.from(today)),
                command.customerId(),
                command.subjectId(),
                command.complaint(),
                command.intake(),
                command.dueDate(),
                today,
                by,
                at);
        orders.save(order);
        events.publish(order.pullEvents());
        return new AcceptedOrder(order.id(), order.number());
    }
}

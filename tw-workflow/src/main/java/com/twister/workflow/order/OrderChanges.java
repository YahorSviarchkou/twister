package com.twister.workflow.order;

import com.twister.domain.access.UserId;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.RepairOrder;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.DomainEventPublisher;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;

/**
 * The steps every use case on an existing order shares: load it, let the aggregate change it on behalf of the current
 * staff member, save it, then publish its events. Publishing after the save keeps listeners from seeing a change that
 * failed to store.
 */
@Component
public class OrderChanges {

    private final OrderRepository orders;
    private final DomainEventPublisher events;
    private final CurrentActor actor;
    private final Clock clock;

    public OrderChanges(OrderRepository orders, DomainEventPublisher events, CurrentActor actor, Clock clock) {
        this.orders = orders;
        this.events = events;
        this.actor = actor;
        this.clock = clock;
    }

    /** Applies a change that returns nothing. */
    public void apply(OrderId id, Change change) {
        applyAndGet(id, (order, by, at) -> {
            change.apply(order, by, at);
            return null;
        });
    }

    /** Applies a change and returns what it produced, for example the id of a new work item. */
    public <R> R applyAndGet(OrderId id, Result<R> change) {
        RepairOrder order = orders.get(id);
        R result = change.apply(order, actor.current().userId(), clock.instant());
        orders.save(order);
        events.publish(order.pullEvents());
        return result;
    }

    /** A change to one order made by {@code by} at {@code at}. */
    @FunctionalInterface
    public interface Change {
        void apply(RepairOrder order, UserId by, Instant at);
    }

    /** A change to one order that produces a result. */
    @FunctionalInterface
    public interface Result<R> {
        R apply(RepairOrder order, UserId by, Instant at);
    }
}

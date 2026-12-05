package com.twister.workflow.order;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.access.UserId;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.RepairOrder;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.DomainEventPublisher;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;

/**
 * The steps every use case on an existing order shares: check that the current staff member may do it, load the
 * order, let the aggregate change it on their behalf, save it, then publish its events. The check comes first, so a
 * denied action reads nothing; publishing after the save keeps listeners from seeing a change that failed to store.
 */
@Component
public class OrderChanges {

    private final OrderRepository orders;
    private final DomainEventPublisher events;
    private final CurrentActor actor;
    private final Clock clock;
    private final AccessPolicy access;

    public OrderChanges(
            OrderRepository orders, DomainEventPublisher events, CurrentActor actor, Clock clock, AccessPolicy access) {
        this.orders = orders;
        this.events = events;
        this.actor = actor;
        this.clock = clock;
        this.access = access;
    }

    /** Applies a change that returns nothing. */
    public void apply(Permission permission, OrderId id, Change change) {
        applyAndGet(permission, id, (order, by, at) -> {
            change.apply(order, by, at);
            return null;
        });
    }

    /**
     * Applies a change and returns what it produced, for example the id of a new work item.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current staff member lacks the permission
     */
    public <R> R applyAndGet(Permission permission, OrderId id, Result<R> change) {
        // Read once: a switch of users during the change must not split it between two people.
        Actor by = actor.current();
        access.require(by, permission);
        RepairOrder order = orders.get(id);
        R result = change.apply(order, by.userId(), clock.instant());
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

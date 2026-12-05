package com.twister.workflow.order;

import com.twister.domain.order.OrderEvent;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Turns every order event into {@link OrdersChanged} once the change is committed, so a screen never reads a change
 * that was rolled back. One use case can raise several events for the same order, so listeners should coalesce
 * refreshes that arrive together.
 */
@Component
public class OrdersChangedAnnouncer {

    private final ApplicationEventPublisher publisher;

    public OrdersChangedAnnouncer(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(OrderEvent event) {
        publisher.publishEvent(new OrdersChanged(Set.of(event.orderId())));
    }
}

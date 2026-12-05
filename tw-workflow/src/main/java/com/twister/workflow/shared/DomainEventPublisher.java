package com.twister.workflow.shared;

import com.twister.domain.shared.DomainEvent;
import java.util.List;

/**
 * Hands domain events to their listeners. Use cases publish after saving, and listeners with side effects run after
 * the commit ({@code @TransactionalEventListener(phase = AFTER_COMMIT)}).
 */
public interface DomainEventPublisher {

    /** Publishes the events in the order they were raised. */
    void publish(List<DomainEvent> events);
}

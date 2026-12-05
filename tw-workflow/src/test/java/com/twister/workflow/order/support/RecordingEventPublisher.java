package com.twister.workflow.order.support;

import com.twister.domain.shared.DomainEvent;
import com.twister.workflow.shared.DomainEventPublisher;
import java.util.ArrayList;
import java.util.List;

public class RecordingEventPublisher implements DomainEventPublisher {

    private final List<DomainEvent> published = new ArrayList<>();

    @Override
    public void publish(List<DomainEvent> events) {
        published.addAll(events);
    }

    public List<DomainEvent> published() {
        return List.copyOf(published);
    }

    public <E extends DomainEvent> List<E> published(Class<E> type) {
        return published.stream().filter(type::isInstance).map(type::cast).toList();
    }
}

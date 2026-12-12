package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryAccessEvents implements AccessEvents {

    private static final Comparator<AccessEvent> BY_TIME = Comparator.comparing(AccessEvent::at)
            .thenComparing(event -> event.id().toString());

    private final List<AccessEvent> events = new ArrayList<>();
    private final Map<UserId, Instant> reads = new HashMap<>();

    @Override
    public synchronized void record(AccessEvent event) {
        events.add(event);
    }

    @Override
    public synchronized List<AccessEvent> since(Instant instant) {
        return events.stream()
                .filter(event -> event.at().isAfter(instant))
                .sorted(BY_TIME)
                .toList();
    }

    @Override
    public synchronized Optional<AccessEvent> latest(UserId subject, AccessEventKind kind) {
        return events.stream()
                .filter(event -> event.subject().equals(subject) && event.kind() == kind)
                .max(BY_TIME);
    }

    @Override
    public synchronized Optional<Instant> seenUntil(UserId owner) {
        return Optional.ofNullable(reads.get(owner));
    }

    @Override
    public synchronized void markSeen(UserId owner, Instant until) {
        reads.merge(owner, until, (previous, next) -> previous.isAfter(next) ? previous : next);
    }
}

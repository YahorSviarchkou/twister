package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryAccessEvents implements AccessEvents {

    private final List<AccessEvent> events = new ArrayList<>();
    private final Map<UserId, Long> reads = new HashMap<>();

    @Override
    public synchronized AccessEvent record(AccessEvent event) {
        AccessEvent stored = event.withSeq(lastSeq() + 1);
        events.add(stored);
        return stored;
    }

    @Override
    public synchronized List<AccessEvent> after(long seq) {
        return events.stream().filter(event -> event.seq() > seq).toList();
    }

    @Override
    public synchronized Optional<AccessEvent> latest(UserId subject, AccessEventKind kind) {
        return events.stream()
                .filter(event -> event.subject().equals(subject) && event.kind() == kind)
                .max(Comparator.comparingLong(AccessEvent::seq));
    }

    @Override
    public synchronized long lastSeq() {
        return events.isEmpty() ? 0 : events.getLast().seq();
    }

    @Override
    public synchronized Optional<Long> seenUpTo(UserId owner) {
        return Optional.ofNullable(reads.get(owner));
    }

    @Override
    public synchronized void markSeen(UserId owner, long seq) {
        reads.merge(owner, seq, Math::max);
    }
}

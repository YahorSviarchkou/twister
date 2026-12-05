package com.twister.domain.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StatusChangeTest {

    private static final UserId USER = new UserId(UUID.randomUUID());
    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");

    @Test
    void acceptsAContinuousHistory() {
        List<StatusChange<String>> history =
                List.of(StatusChange.initial("A", USER, NOW), new StatusChange<>("A", "B", USER, NOW, "note"));

        List<StatusChange<String>> checked = StatusChange.requireChain(history);

        assertEquals(history, checked);
        assertNull(checked.getFirst().from());
    }

    @Test
    void rejectsAnEmptyHistory() {
        assertThrows(DomainException.class, () -> StatusChange.requireChain(List.<StatusChange<String>>of()));
    }

    @Test
    void rejectsAHistoryWithoutAnInitialEntry() {
        var history = List.of(new StatusChange<>("A", "B", USER, NOW, null));

        assertThrows(DomainException.class, () -> StatusChange.requireChain(history));
    }

    @Test
    void rejectsAGapInTheHistory() {
        var history = List.of(StatusChange.initial("A", USER, NOW), new StatusChange<>("C", "D", USER, NOW, null));

        var error = assertThrows(DomainException.class, () -> StatusChange.requireChain(history));
        assertEquals("history.broken", error.messageKey());
    }
}

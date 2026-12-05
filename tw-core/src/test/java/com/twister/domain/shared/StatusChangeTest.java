package com.twister.domain.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import org.junit.jupiter.api.Test;

class StatusChangeTest {

    private static final UserId USER = new UserId(UUID.randomUUID());
    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final Set<String> STEPS = Set.of("A>B", "B>C");
    private static final BiPredicate<String, String> ALLOWED = (from, to) -> STEPS.contains(from + ">" + to);

    @Test
    void acceptsAHistoryTheMachineCouldProduce() {
        List<StatusChange<String>> history = List.of(
                StatusChange.initial("A", USER, NOW),
                new StatusChange<>("A", "B", USER, NOW, "note"),
                new StatusChange<>("B", "C", USER, NOW, null));

        List<StatusChange<String>> checked = StatusChange.requireChain(history, "A", ALLOWED);

        assertEquals(history, checked);
        assertNull(checked.getFirst().from());
    }

    @Test
    void rejectsAnEmptyHistory() {
        assertBroken(List.of());
    }

    @Test
    void rejectsAHistoryWithoutAnInitialEntry() {
        assertBroken(List.of(new StatusChange<>("A", "B", USER, NOW, null)));
    }

    @Test
    void rejectsAHistoryThatStartsElsewhere() {
        assertBroken(List.of(StatusChange.initial("B", USER, NOW)));
    }

    @Test
    void rejectsAGapInTheHistory() {
        assertBroken(List.of(StatusChange.initial("A", USER, NOW), new StatusChange<>("B", "C", USER, NOW, null)));
    }

    @Test
    void rejectsAStepNoTransitionMakes() {
        assertBroken(List.of(StatusChange.initial("A", USER, NOW), new StatusChange<>("A", "C", USER, NOW, null)));
    }

    @Test
    void rejectsAChangeToTheSameStatus() {
        var error = assertThrows(DomainException.class, () -> new StatusChange<>("A", "A", USER, NOW, null));

        assertEquals("history.broken", error.messageKey());
    }

    private static void assertBroken(List<StatusChange<String>> history) {
        var error = assertThrows(DomainException.class, () -> StatusChange.requireChain(history, "A", ALLOWED));
        assertEquals("history.broken", error.messageKey());
    }
}

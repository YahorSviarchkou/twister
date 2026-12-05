package com.twister.domain.shared.fsm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StateMachineTest {

    enum Light {
        RED,
        GREEN,
        BROKEN
    }

    enum Signal {
        GO,
        STOP,
        BREAK
    }

    record Crossing(boolean clear, boolean powered) {}

    private static final StateMachine<Light, Signal, Crossing> MACHINE = StateMachine.<Light, Signal, Crossing>builder(
                    Light.class)
            .on(Light.RED, Signal.GO)
            .to(Light.GREEN)
            .guard(Guard.<Crossing>require(Crossing::powered, "light.unpowered")
                    .and(Guard.require(Crossing::clear, "crossing.busy")))
            .on(Light.GREEN, Signal.STOP)
            .to(Light.RED)
            .onAnyOf(EnumSet.of(Light.RED, Light.GREEN), Signal.BREAK)
            .to(Light.BROKEN)
            .build();

    @Test
    void firesAnAllowedTransition() {
        assertEquals(Light.GREEN, MACHINE.fire(new Crossing(true, true), Light.RED, Signal.GO));
        assertEquals(Light.BROKEN, MACHINE.fire(new Crossing(false, false), Light.GREEN, Signal.BREAK));
    }

    @Test
    void rejectsAMissingTransition() {
        var error = assertThrows(
                IllegalTransitionException.class, () -> MACHINE.fire(new Crossing(true, true), Light.RED, Signal.STOP));

        assertEquals(Light.RED, error.from());
        assertEquals(Signal.STOP, error.action());
        assertEquals("transition.illegal", error.messageKey());
    }

    @Test
    void reportsTheFirstGuardThatBlocks() {
        var unpowered = assertThrows(
                GuardViolationException.class, () -> MACHINE.fire(new Crossing(false, false), Light.RED, Signal.GO));
        var busy = assertThrows(
                GuardViolationException.class, () -> MACHINE.fire(new Crossing(false, true), Light.RED, Signal.GO));

        assertEquals("light.unpowered", unpowered.reason());
        assertEquals("crossing.busy", busy.reason());
        assertEquals(Signal.GO, busy.action());
    }

    @Test
    void listsOnlyActionsThatWouldSucceed() {
        assertEquals(Set.of(Signal.GO, Signal.BREAK), MACHINE.available(new Crossing(true, true), Light.RED));
        assertEquals(Set.of(Signal.BREAK), MACHINE.available(new Crossing(false, true), Light.RED));
        assertEquals(Set.of(), MACHINE.available(new Crossing(true, true), Light.BROKEN));
    }

    @Test
    void exposesTargetsWithoutGuards() {
        assertEquals(Optional.of(Light.GREEN), MACHINE.target(Light.RED, Signal.GO));
        assertEquals(Optional.empty(), MACHINE.target(Light.BROKEN, Signal.GO));
    }

    @Test
    void knowsWhichStepsSomeActionMakes() {
        assertTrue(MACHINE.leadsTo(Light.RED, Light.GREEN));
        assertTrue(MACHINE.leadsTo(Light.GREEN, Light.BROKEN));
        assertFalse(MACHINE.leadsTo(Light.RED, Light.RED));
        assertFalse(MACHINE.leadsTo(Light.BROKEN, Light.RED));
    }

    @Test
    void rejectsDuplicateTransitions() {
        var builder = StateMachine.<Light, Signal, Crossing>builder(Light.class)
                .on(Light.RED, Signal.GO)
                .to(Light.GREEN);
        var duplicate = builder.on(Light.RED, Signal.GO);

        assertThrows(IllegalStateException.class, () -> duplicate.to(Light.BROKEN));
    }

    @Test
    void rejectsAGuardWithoutATransition() {
        var builder = StateMachine.<Light, Signal, Crossing>builder(Light.class);

        assertThrows(IllegalStateException.class, () -> builder.guard(Guard.always()));
    }
}

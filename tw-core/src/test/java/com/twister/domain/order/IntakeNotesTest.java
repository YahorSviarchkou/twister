package com.twister.domain.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

class IntakeNotesTest {

    @Test
    void blankNotesCountAsNothingNoted() {
        assertEquals(IntakeNotes.NONE, new IntakeNotes(" ", "\n"));
        assertNull(IntakeNotes.NONE.condition());
        assertNull(IntakeNotes.NONE.itemsLeft());
    }

    @Test
    void notesAreStripped() {
        assertEquals(new IntakeNotes("Scratched frame", "Charger"), new IntakeNotes(" Scratched frame ", "Charger\n"));
    }

    @Test
    void aListKeepsItsLinesWithoutBlankOnes() {
        assertEquals("Charger\nKey", new IntakeNotes(null, "Charger \r\n\n\n Key\n").itemsLeft());

        String tenLines = "x\n".repeat(IntakeNotes.MAX_LINES);
        assertEquals(
                IntakeNotes.MAX_LINES,
                new IntakeNotes(tenLines, null).condition().lines().count());
        assertThrows(DomainException.class, () -> new IntakeNotes(tenLines + "x", null));
    }

    @Test
    void notesHaveToFitOnTheReceipt() {
        String longest = "x".repeat(IntakeNotes.MAX_LENGTH);
        assertEquals(longest, new IntakeNotes(longest, longest).itemsLeft());

        assertEquals(
                "order.intake.condition.tooLong",
                assertThrows(DomainException.class, () -> new IntakeNotes(longest + "x", null))
                        .messageKey());
        assertEquals(
                "order.intake.itemsLeft.tooLong",
                assertThrows(DomainException.class, () -> new IntakeNotes(null, longest + "x"))
                        .messageKey());
    }
}

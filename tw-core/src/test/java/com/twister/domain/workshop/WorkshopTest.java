package com.twister.domain.workshop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.twister.domain.shared.DomainException;
import org.junit.jupiter.api.Test;

class WorkshopTest {

    @Test
    void aNewInstallationHasNoDetailsAndPrintsOnA4() {
        Workshop workshop = Workshop.notSetUp();

        assertFalse(workshop.isSetUp());
        assertNull(workshop.details());
        assertEquals(PaperFormat.A4, workshop.paperFormat());
        assertEquals(0, workshop.version());
    }

    @Test
    void savedDetailsSetTheWorkshopUp() {
        var details = new WorkshopDetails("Spica", null, null, null, null, null, null);

        assertTrue(new Workshop(details, PaperFormat.ROLL_80, 1).isSetUp());
    }

    @Test
    void needsAPaperFormat() {
        var error = assertThrows(DomainException.class, () -> new Workshop(null, null, 0));

        assertEquals("workshop.paperFormat.missing", error.messageKey());
    }
}

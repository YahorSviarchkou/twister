package com.twister.domain.workshop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.twister.domain.shared.DomainException;
import java.util.Currency;
import java.util.List;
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
        var details = new WorkshopDetails("Spica", null, null, null, null, null, null, null);

        assertTrue(new Workshop(details, PaperFormat.ROLL_80, null, 1).isSetUp());
    }

    @Test
    void needsAPaperFormat() {
        var error = assertThrows(DomainException.class, () -> new Workshop(null, null, null, 0));

        assertEquals("workshop.paperFormat.missing", error.messageKey());
    }

    // Amounts are stored with two decimals (tw-docs/adr/0012).
    @Test
    void takesOnlyACurrencyWithTwoDecimals() {
        assertEquals(
                "BYN",
                new Workshop(null, PaperFormat.A4, Currency.getInstance("BYN"), 0)
                        .currency()
                        .getCurrencyCode());

        for (String code : List.of("JPY", "KWD")) {
            Currency currency = Currency.getInstance(code);
            assertFalse(Workshop.supports(currency));
            var error = assertThrows(DomainException.class, () -> new Workshop(null, PaperFormat.A4, currency, 0));
            assertEquals("workshop.currency.decimals", error.messageKey());
        }
    }
}

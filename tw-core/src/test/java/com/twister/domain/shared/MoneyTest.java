package com.twister.domain.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void rejectsNegativeAmounts() {
        var error = assertThrows(DomainException.class, () -> new Money(-1));

        assertEquals("money.negative", error.messageKey());
        assertEquals(-1L, error.args()[0]);
    }

    @Test
    void addsAndMultiplies() {
        assertEquals(new Money(2_500), new Money(1_000).plus(new Money(1_500)));
        assertEquals(new Money(3_000), new Money(1_000).times(3));
        assertEquals(Money.ZERO, new Money(1_000).times(0));
    }

    @Test
    void rejectsNegativeQuantityAndOverflow() {
        assertThrows(DomainException.class, () -> new Money(1_000).times(-1));
        assertThrows(ArithmeticException.class, () -> new Money(Long.MAX_VALUE).plus(new Money(1)));
        assertThrows(ArithmeticException.class, () -> new Money(Long.MAX_VALUE).times(2));
    }

    @Test
    void compares() {
        assertTrue(new Money(999).isLessThan(new Money(1_000)));
        assertFalse(new Money(1_000).isLessThan(new Money(1_000)));
        assertTrue(new Money(1_001).compareTo(new Money(1_000)) > 0);
    }
}

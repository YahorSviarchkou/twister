package com.twister.domain.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.shared.DomainException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PinTest {

    @ParameterizedTest
    @ValueSource(strings = {"0000", "12345", "987654"})
    void acceptsFourToSixDigits(String digits) {
        assertEquals(digits, new Pin(digits).digits());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "123", "1234567", "12a4", "12 34", "١٢٣٤", "１２３４", "-123"})
    void rejectsAnythingElse(String digits) {
        var error = assertThrows(DomainException.class, () -> new Pin(digits));

        assertEquals("access.pin.format", error.messageKey());
        assertEquals(0, error.args().length, "the digits must not reach the log");
    }

    @Test
    void hidesTheDigits() {
        assertFalse(new Pin("2468").toString().contains("2468"));
        assertFalse(new PinHash("{bcrypt}$2a$10$secret").toString().contains("secret"));
    }

    @Test
    void aHashIsNeverBlank() {
        assertThrows(IllegalArgumentException.class, () -> new PinHash(" "));
    }
}

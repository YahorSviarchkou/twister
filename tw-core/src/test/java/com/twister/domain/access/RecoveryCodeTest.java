package com.twister.domain.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.shared.DomainException;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class RecoveryCodeTest {

    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTVWXYZ";

    @Test
    void acceptsEveryAlphabetSymbolAndGeneratesEightOfThem() {
        for (char symbol : ALPHABET.toCharArray()) {
            String value = String.valueOf(symbol).repeat(8);
            assertEquals(value, RecoveryCode.parse(value).value());
        }
        var random = new Random(41);
        for (int i = 0; i < 100; i++) {
            String value = RecoveryCode.random(random).value();
            assertEquals(value, RecoveryCode.parse(value).value());
        }
    }

    @Test
    void normalizesSeparatorsCaseAndBothKeyboardLayouts() {
        assertEquals("23ABCDXY", RecoveryCode.parse(" 23aB -\tcD\u00A0xY\n").value());
        assertEquals(
                "QWERTYUIOP[]ASDFGHJKL;'ZXCVBNM,.S]'`",
                RecoveryCode.normalize("ЙцУкЕнГшЩзХъ ФыВаПрОлДжЭ ЯчСмИтЬбЮ ІїЄґ"));
        assertEquals("2345ASDF", RecoveryCode.parse("2345-фІва").value());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"2345 ABC", "2345 ABCDE", "2345 A1C0", "2345 ILOU", "2345 ABC!", "2345 ABCх", "2345 ABїҐ"})
    void malformedCodesNeverAppearInTheError(String typed) {
        var error = assertThrows(DomainException.class, () -> RecoveryCode.parse(typed));
        assertEquals("access.recovery.code.format", error.messageKey());
        assertEquals(0, error.args().length);
    }

    @Test
    void formatsForDisplayAndHidesSecretsFromLogs() {
        var code = new RecoveryCode("2345ABCD");
        assertEquals("2345-ABCD", code.formatted());
        assertEquals("RecoveryCode[****]", code.toString());
        assertEquals("RecoveryCodeHash[****]", new RecoveryCodeHash("{bcrypt}secret").toString());
        assertThrows(IllegalArgumentException.class, () -> new RecoveryCodeHash(" "));
    }
}

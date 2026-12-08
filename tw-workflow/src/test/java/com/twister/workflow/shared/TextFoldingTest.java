package com.twister.workflow.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class TextFoldingTest {

    @Test
    void lowersCyrillicAndLatinLetters() {
        assertThat(TextFolding.fold("ПЕТРОВА Petrova")).isEqualTo("петрова petrova");
    }

    @Test
    void writesYoAsYeInEitherCase() {
        assertThat(TextFolding.fold("Королёв")).isEqualTo("королев");
        assertThat(TextFolding.fold("ЁЛКИН")).isEqualTo("елкин");
    }

    @Test
    void keepsNull() {
        assertThat(TextFolding.fold(null)).isNull();
    }

    @Test
    void foldsIndependentlyOfTheDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr"));

            assertThat(TextFolding.fold("TITAN")).isEqualTo("titan");
        } finally {
            Locale.setDefault(previous);
        }
    }
}

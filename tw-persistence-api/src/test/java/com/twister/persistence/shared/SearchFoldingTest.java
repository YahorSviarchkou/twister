package com.twister.persistence.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchFoldingTest {

    @Test
    void lowersCyrillicAndLatinLetters() {
        assertThat(SearchFolding.fold("ПЕТРОВА Petrova")).isEqualTo("петрова petrova");
    }

    @Test
    void writesYoAsYeInEitherCase() {
        assertThat(SearchFolding.fold("Королёв")).isEqualTo("королев");
        assertThat(SearchFolding.fold("ЁЛКИН")).isEqualTo("елкин");
    }

    @Test
    void keepsNull() {
        assertThat(SearchFolding.fold(null)).isNull();
    }

    @Test
    void patternFindsTheFoldedTermAnywhereWithWildcardsEscaped() {
        assertThat(SearchFolding.containsPattern("Ёж")).isEqualTo("%еж%");
        assertThat(SearchFolding.containsPattern("50%_A\\b")).isEqualTo("%50\\%\\_a\\\\b%");
    }
}

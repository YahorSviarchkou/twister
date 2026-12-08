package com.twister.persistence.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchFoldingTest {

    @Test
    void patternFindsTheFoldedTermAnywhereWithWildcardsEscaped() {
        assertThat(SearchFolding.containsPattern("Ёж")).isEqualTo("%еж%");
        assertThat(SearchFolding.containsPattern("50%_A\\b")).isEqualTo("%50\\%\\_a\\\\b%");
    }
}

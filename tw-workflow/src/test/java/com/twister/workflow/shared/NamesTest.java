package com.twister.workflow.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class NamesTest {

    @Test
    void matchesNamesIgnoringCaseAndReadingYoAsYe() {
        assertThat(Names.matches("королев", "Королёв")).isTrue();
        assertThat(Names.matches("КОРОЛЁВ", "Королёв")).isTrue();
    }

    @Test
    void requiresEveryWordAcrossTheTexts() {
        assertThat(Names.matches("  королев  ПЕТР  ", "Пётр", "Королёв")).isTrue();
        assertThat(Names.matches("королев Олег", "Пётр", "Королёв")).isFalse();
    }

    @Test
    void aBlankQueryMatchesEverything() {
        assertThat(Names.matches(" \t ", (String) null)).isTrue();
    }

    @Test
    void skipsNullTexts() {
        assertThat(Names.matches("королев", null, "Королёв")).isTrue();
        assertThat(Names.matches("королев", (String) null)).isFalse();
    }

    @Test
    void takenIgnoresCaseAndKeepsYoDistinct() {
        List<String> names = List.of("КОРОЛЁВ");

        assertThat(Names.taken(names, name -> name, name -> name, "Королев", null))
                .isFalse();
        assertThat(Names.taken(names, name -> name, name -> name, "королёв", null))
                .isTrue();
    }
}

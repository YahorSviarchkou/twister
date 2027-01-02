package com.twister.workflow.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.shared.DomainException;
import java.util.List;
import java.util.ResourceBundle;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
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

    @Test
    void namesAndDescriptionsOfCataloguesAreLimited() {
        assertThat(Names.required("spare", " " + "n".repeat(120) + " ", null)).hasSize(120);
        assertThat(Names.description("spare", " ", null)).isNull();
        assertThat(Names.description("spare", "d".repeat(500), null)).hasSize(500);
        assertRefused("spare.name.missing", () -> Names.required("spare", " ", null));
        // Another field of an item stored before the limits can still be changed.
        assertThat(Names.required("spare", "n".repeat(121), "n".repeat(121))).hasSize(121);
        assertThat(Names.description("spare", "d".repeat(501), "d".repeat(501))).hasSize(501);
        // Every kind has its own message, found by this key in the bundles.
        for (String what : List.of("serviceType", "spare", "spareType", "spareBrand", "vehicleBrand")) {
            assertRefused(what + ".name.tooLong", () -> Names.required(what, "n".repeat(121), null));
            assertThat(ResourceBundle.getBundle("i18n.workflow.messages").containsKey(what + ".name.tooLong"))
                    .as(what)
                    .isTrue();
        }
        assertRefused("serviceType.description.tooLong", () -> Names.description("serviceType", "d".repeat(501), null));
    }

    private static void assertRefused(String key, ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.messageKey()).isEqualTo(key));
    }
}

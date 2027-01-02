package com.twister.domain.workshop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.shared.DomainException;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class WorkshopDetailsTest {

    @Test
    void stripsTheTextsAndKeepsTheLinesOfTheTerms() {
        var details = new WorkshopDetails(
                "  Велосервис «Спица» ",
                " ул. Лесная, 14 ",
                "+7 495 120-44-80",
                "spica@velo.ru",
                "spica.ru",
                "770123456789",
                "\nThe workshop keeps the vehicle for 30 days.\nWarranty: 30 days.\n  ",
                null);

        assertEquals("Велосервис «Спица»", details.name());
        assertEquals("ул. Лесная, 14", details.address());
        assertEquals("+7 495 120-44-80", details.phone());
        assertEquals("The workshop keeps the vehicle for 30 days.\nWarranty: 30 days.", details.intakeTerms());
    }

    @Test
    void blankOptionalTextsAreNotGiven() {
        var details = new WorkshopDetails("Spica", " ", "", null, "\t", " \n ", "", " \n");

        assertNull(details.address());
        assertNull(details.phone());
        assertNull(details.email());
        assertNull(details.website());
        assertNull(details.taxId());
        assertNull(details.intakeTerms());
        assertNull(details.warranty());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\n"})
    void needsAName(String name) {
        var error = assertThrows(
                DomainException.class, () -> new WorkshopDetails(name, null, null, null, null, null, null, null));

        assertEquals("workshop.name.missing", error.messageKey());
    }

    static Stream<Arguments> limits() {
        return Stream.of(
                limit(
                        "name",
                        WorkshopDetails.NAME_MAX,
                        text -> details(text, null, null, null, null, null, null, null)),
                limit(
                        "address",
                        WorkshopDetails.ADDRESS_MAX,
                        text -> details("W", text, null, null, null, null, null, null)),
                limit(
                        "phone",
                        WorkshopDetails.PHONE_MAX,
                        text -> details("W", null, text, null, null, null, null, null)),
                limit(
                        "email",
                        WorkshopDetails.EMAIL_MAX,
                        text -> details("W", null, null, text, null, null, null, null)),
                limit(
                        "website",
                        WorkshopDetails.WEBSITE_MAX,
                        text -> details("W", null, null, null, text, null, null, null)),
                limit(
                        "taxId",
                        WorkshopDetails.TAX_ID_MAX,
                        text -> details("W", null, null, null, null, text, null, null)),
                limit(
                        "intakeTerms",
                        WorkshopDetails.INTAKE_TERMS_MAX,
                        text -> details("W", null, null, null, null, null, text, null)),
                limit(
                        "warranty",
                        WorkshopDetails.WARRANTY_MAX,
                        text -> details("W", null, null, null, null, null, null, text)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("limits")
    void everyTextHasALimitInCharacters(String field, int max, Function<String, WorkshopDetails> withText) {
        // Cyrillic and a letter outside the basic plane count one character each.
        String longest = "Ж".repeat(max - 1) + "𝔄";
        withText.apply(longest);
        // Blanks around the text are not counted.
        withText.apply(" " + longest + " ");

        var error = assertThrows(DomainException.class, () -> withText.apply(longest + "Ж"));

        assertEquals("workshop." + field + ".tooLong", error.messageKey());
    }

    private static Arguments limit(String field, int max, Function<String, WorkshopDetails> withText) {
        return Arguments.of(field, max, withText);
    }

    private static WorkshopDetails details(
            String name,
            String address,
            String phone,
            String email,
            String website,
            String taxId,
            String terms,
            String warranty) {
        return new WorkshopDetails(name, address, phone, email, website, taxId, terms, warranty);
    }
}

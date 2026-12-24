package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class LocalizedDatesTest {

    private static final Clock CHRISTMAS_EVE = Clock.fixed(Instant.parse("2026-12-24T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate DAY = LocalDate.of(2026, 12, 28);

    private final LocalizedDates american = new LocalizedDates(Locale.US, CHRISTMAS_EVE);
    private final LocalizedDates russian = new LocalizedDates(Locale.forLanguageTag("ru-RU"), CHRISTMAS_EVE);

    /** Issue 222: 12/28/26 and 28.12.2026 were not understood, and the date chosen before came back. */
    @Test
    void readsDayAndMonthInTheOrderOfTheLanguage() {
        for (String typed : List.of("12/28/2026", "12/28/26", "12.28.2026", "12-28-26", "12 28 2026", " 12/28 ")) {
            assertThat(american.parse(typed)).as(typed).contains(DAY);
        }
        for (String typed :
                List.of("28.12.2026", "28.12.26", "28/12/2026", "28-12-26", "28 12 2026", "28.12", "28.12.")) {
            assertThat(russian.parse(typed)).as(typed).contains(DAY);
        }
        assertThat(american.parse("4/12/2026")).contains(LocalDate.of(2026, 4, 12));
        assertThat(russian.parse("4.12.2026")).contains(LocalDate.of(2026, 12, 4));
        assertThat(new LocalizedDates(Locale.UK, CHRISTMAS_EVE).parse("28/12/2026"))
                .contains(DAY);
    }

    @Test
    void readsAYearInFrontInEveryLanguage() {
        assertThat(american.parse("2026-12-28")).contains(DAY);
        assertThat(russian.parse("2026-12-28")).contains(DAY);
        // Hungarian writes the year first, also a short one.
        var hungarian = new LocalizedDates(Locale.forLanguageTag("hu-HU"), CHRISTMAS_EVE);
        assertThat(hungarian.parse("26. 12. 28.")).contains(DAY);
        assertThat(hungarian.parse("12.28")).contains(DAY);
    }

    @Test
    void readsBackWhatItShows() {
        assertThat(american.parse(american.format(DAY))).contains(DAY);
        assertThat(russian.parse(russian.format(DAY))).contains(DAY);
    }

    @Test
    void withoutAYearTakesTheNearestSuchDay() {
        assertThat(russian.parse("4.01")).contains(LocalDate.of(2027, 1, 4));
        // Just gone: the order refuses a day in the past, which is better than a promise a year ahead.
        assertThat(russian.parse("20.12")).contains(LocalDate.of(2026, 12, 20));
    }

    @Test
    void refusesWhatIsNoDate() {
        for (String typed :
                List.of("", "tomorrow", "28", "31.02.2026", "28.13", "29.02", "28.12.026", "28.12.6", "128.12.2026")) {
            assertThat(russian.parse(typed)).as(typed).isEmpty();
        }
        assertThat(american.parse("28/12/2026")).isEmpty();
        // Written like a date shown, and still not in the calendar.
        assertThat(american.parse("Feb 31, 2027")).isEmpty();
    }
}

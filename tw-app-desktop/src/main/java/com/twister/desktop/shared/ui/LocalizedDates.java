package com.twister.desktop.shared.ui;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/** Dates shown and typed in the selected language, not the one of the operating system. */
public final class LocalizedDates {

    // Two numbers and an optional third: 4.12, 04/12/26, 4-12-2026, 2026 12 4.
    private static final Pattern NUMBERS =
            Pattern.compile("(\\d{1,4})[./\\- ]+(\\d{1,2})(?:[./\\- ]+(\\d{4}|\\d{1,2}))?\\.?");
    private static final int CENTURY = 2000;

    private final DateTimeFormatter format;
    private final DateTimeFormatter shown;
    private final Clock clock;
    private final boolean dayFirst;
    private final boolean yearFirst;

    public LocalizedDates(Locale locale, Clock clock) {
        this.clock = clock;
        format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
        // Strict, or February 31 would be read as the 28th; that needs the era, which nobody writes.
        shown = new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .append(format)
                .parseDefaulting(ChronoField.ERA, 1)
                .toFormatter(locale)
                .withResolverStyle(ResolverStyle.STRICT);
        String order = DateTimeFormatterBuilder.getLocalizedDateTimePattern(
                FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale);
        dayFirst = order.indexOf('d') < order.indexOf('M');
        yearFirst = order.indexOf('y') < order.indexOf('M') && order.indexOf('y') < order.indexOf('d');
    }

    public String format(LocalDate date) {
        return format.format(date);
    }

    /**
     * Reads a date as {@link #format} writes it, or in digits: day and month in the order of the language, the year
     * with two or four digits, or first with four. Without a year it is the nearest such day, so a day just gone stays
     * in the past instead of moving a year ahead unnoticed.
     *
     * @return empty for text that is no date
     */
    public Optional<LocalDate> parse(String text) {
        String typed = text.strip();
        try {
            return Optional.of(LocalDate.parse(typed, shown));
        } catch (DateTimeParseException notAsFormatted) {
            Matcher numbers = NUMBERS.matcher(typed);
            return numbers.matches()
                    ? ofNumbers(numbers.group(1), numbers.group(2), numbers.group(3))
                    : Optional.empty();
        }
    }

    private Optional<LocalDate> ofNumbers(String first, String second, String third) {
        if (third == null) {
            return first.length() > 2 ? Optional.empty() : nearest(monthOf(first, second), dayOf(first, second));
        }
        if (first.length() == 4) {
            return date(year(first), Integer.parseInt(second), Integer.parseInt(third));
        }
        if (first.length() > 2) {
            return Optional.empty();
        }
        if (yearFirst && third.length() <= 2) {
            return first.length() == 2
                    ? date(year(first), Integer.parseInt(second), Integer.parseInt(third))
                    : Optional.empty();
        }
        return third.length() == 1 ? Optional.empty() : date(year(third), monthOf(first, second), dayOf(first, second));
    }

    private int monthOf(String first, String second) {
        return Integer.parseInt(dayFirst ? second : first);
    }

    private int dayOf(String first, String second) {
        return Integer.parseInt(dayFirst ? first : second);
    }

    private static int year(String digits) {
        int year = Integer.parseInt(digits);
        return digits.length() == 2 ? CENTURY + year : year;
    }

    private Optional<LocalDate> nearest(int month, int day) {
        var today = LocalDate.now(clock);
        int year = today.getYear();
        return IntStream.rangeClosed(year - 1, year + 1)
                .mapToObj(candidate -> date(candidate, month, day))
                .flatMap(Optional::stream)
                .min(Comparator.comparingLong(date -> Math.abs(ChronoUnit.DAYS.between(today, date))));
    }

    private static Optional<LocalDate> date(int year, int month, int day) {
        try {
            return Optional.of(LocalDate.of(year, month, day));
        } catch (DateTimeException noSuchDay) {
            return Optional.empty();
        }
    }
}

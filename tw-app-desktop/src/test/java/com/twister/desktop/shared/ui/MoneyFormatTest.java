package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.shared.Money;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class MoneyFormatTest {

    private static final Locale RUSSIAN = Locale.forLanguageTag("ru-RU");

    @Test
    void groupsDigitsAndShowsTwoDecimalsTheWayTheLanguageDoes() {
        assertThat(MoneyFormat.format(new Money(1_245_000), Locale.US)).isEqualTo("12,450.00");
        // Russian groups with a no-break space, so an amount never wraps.
        assertThat(MoneyFormat.format(new Money(1_245_000), RUSSIAN)).isEqualTo("12 450,00");
    }

    @Test
    void keepsTheMinorUnitsOfSmallAmounts() {
        assertThat(MoneyFormat.format(Money.ZERO, Locale.US)).isEqualTo("0.00");
        assertThat(MoneyFormat.format(new Money(5), Locale.US)).isEqualTo("0.05");
        assertThat(MoneyFormat.format(new Money(120), RUSSIAN)).isEqualTo("1,20");
    }

    @Test
    void formatsTheLargestAmountExactly() {
        assertThat(MoneyFormat.format(new Money(Long.MAX_VALUE), Locale.US)).isEqualTo("92,233,720,368,547,758.07");
    }

    @Test
    void readsAmountsAsTheLanguageWritesThem() {
        assertThat(MoneyFormat.parse("12,450.5", Locale.US)).contains(new Money(1_245_050));
        assertThat(MoneyFormat.parse(" 12450 ", Locale.US)).contains(new Money(1_245_000));
        assertThat(MoneyFormat.parse("12 450,05", RUSSIAN)).contains(new Money(1_245_005));
        assertThat(MoneyFormat.parse(MoneyFormat.format(new Money(1_245_000), RUSSIAN), RUSSIAN))
                .contains(new Money(1_245_000));
        assertThat(MoneyFormat.parse("0", RUSSIAN)).contains(Money.ZERO);
    }

    /** Issue 217: English read the comma of 12,50 as grouping and stored 1250.00. */
    @Test
    void takesAPointOrACommaBeforeOneOrTwoDigitsAsTheDecimalSeparator() {
        for (Locale locale : List.of(Locale.US, RUSSIAN, Locale.GERMANY)) {
            for (String separator : List.of(".", ",")) {
                assertThat(MoneyFormat.parse("12" + separator + "50", locale)).contains(new Money(12_50));
                assertThat(MoneyFormat.parse("1250" + separator + "50", locale)).contains(new Money(1_250_50));
                assertThat(MoneyFormat.parse("1500" + separator + "5", locale)).contains(new Money(1_500_50));
                assertThat(MoneyFormat.parse("0" + separator + "05", locale)).contains(new Money(5));
                assertThat(MoneyFormat.parse(separator + "50", locale)).contains(new Money(50));
            }
            assertThat(MoneyFormat.parse("1,250.50", locale)).contains(new Money(1_250_50));
            assertThat(MoneyFormat.parse("1.250,50", locale)).contains(new Money(1_250_50));
            assertThat(MoneyFormat.parse("1 250,50", locale)).contains(new Money(1_250_50));
        }
    }

    @Test
    void takesGroupsOfThreeOnlyWithTheSeparatorOfTheLanguage() {
        assertThat(MoneyFormat.parse("1,250", Locale.US)).contains(new Money(1_250_00));
        assertThat(MoneyFormat.parse("1,250,000", Locale.US)).contains(new Money(1_250_000_00));
        assertThat(MoneyFormat.parse("1 250", RUSSIAN)).contains(new Money(1_250_00));
        assertThat(MoneyFormat.parse("1.250", Locale.GERMANY)).contains(new Money(1_250_00));

        // One and a quarter with a digit too many, or a thousand: nobody can tell.
        assertThat(MoneyFormat.parse("1.250", Locale.US)).isEmpty();
        assertThat(MoneyFormat.parse("1.250", RUSSIAN)).isEmpty();
        assertThat(MoneyFormat.parse("1,250", RUSSIAN)).isEmpty();
    }

    @Test
    void refusesMisplacedSeparators() {
        for (Locale locale : List.of(Locale.US, RUSSIAN, Locale.GERMANY)) {
            for (String text : List.of(
                    "12 50",
                    "1,25,000",
                    "1250,000",
                    "12,5000",
                    "0,500",
                    "1,250,50",
                    "1.250.50",
                    "1,250 000",
                    "1,,250",
                    "12,",
                    ",",
                    "1 2,50")) {
                assertThat(MoneyFormat.parse(text, locale)).as(text).isEmpty();
            }
        }
    }

    @Test
    void readsBackWhatItFormats() {
        // India groups by two after the first three, Egypt and Bangladesh have digits of their own.
        for (String tag : List.of("en-US", "ru-RU", "de-DE", "de-CH", "ka-GE", "en-IN", "ar-EG", "bn-BD")) {
            Locale locale = Locale.forLanguageTag(tag);
            for (long minor : List.of(0L, 5L, 99_999L, 100_000L, 123_456_789L, Long.MAX_VALUE)) {
                var money = new Money(minor);
                assertThat(MoneyFormat.parse(MoneyFormat.format(money, locale), locale))
                        .as(tag)
                        .contains(money);
            }
        }
    }

    @Test
    void refusesWhatIsNoAmount() {
        assertThat(MoneyFormat.parse("", Locale.US)).isEmpty();
        assertThat(MoneyFormat.parse(null, Locale.US)).isEmpty();
        assertThat(MoneyFormat.parse("12a", Locale.US)).isEmpty();
        assertThat(MoneyFormat.parse("-5", Locale.US)).isEmpty();
        assertThat(MoneyFormat.parse("1.005", Locale.US)).isEmpty();
        assertThat(MoneyFormat.parse("99999999999999999999", Locale.US)).isEmpty();
        assertThat(MoneyFormat.parse("92233720368547758.08", Locale.US)).isEmpty();
    }

    @Test
    void notANumberAndInfinityAreNoAmount() {
        for (Locale locale : List.of(Locale.US, RUSSIAN)) {
            var symbols = DecimalFormatSymbols.getInstance(locale);
            assertThat(MoneyFormat.parse(symbols.getNaN(), locale)).isEmpty();
            assertThat(MoneyFormat.parse(symbols.getInfinity(), locale)).isEmpty();
        }
    }
}

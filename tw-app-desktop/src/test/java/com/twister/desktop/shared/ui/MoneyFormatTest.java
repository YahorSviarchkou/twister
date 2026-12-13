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

    @Test
    void takesAKeypadPointWhereTheLanguageHasADecimalComma() {
        assertThat(MoneyFormat.parse("1300.50", RUSSIAN)).contains(new Money(130_050));
        // German groups with a point, so a point there is never a decimal separator.
        assertThat(MoneyFormat.parse("1.300,50", Locale.GERMANY)).contains(new Money(130_050));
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

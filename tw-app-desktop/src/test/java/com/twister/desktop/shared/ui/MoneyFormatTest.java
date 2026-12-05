package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.shared.Money;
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
}

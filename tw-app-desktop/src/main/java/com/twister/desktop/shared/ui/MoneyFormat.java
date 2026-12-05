package com.twister.desktop.shared.ui;

import com.twister.domain.shared.Money;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

/** Amounts as text in the selected language: its digit grouping and decimal separator, always two decimals. */
// TODO(tw-35): no currency symbol and a fixed two decimals until the currency of an installation is decided.
public final class MoneyFormat {

    private static final int DECIMALS = 2;

    private MoneyFormat() {}

    public static String format(Money money, Locale locale) {
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMinimumFractionDigits(DECIMALS);
        format.setMaximumFractionDigits(DECIMALS);
        return format.format(BigDecimal.valueOf(money.minor(), DECIMALS));
    }
}

package com.twister.desktop.shared.ui;

import com.twister.domain.shared.Money;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Amounts as text in the selected language: its digit grouping and decimal separator, always two decimals. */
// TODO(tw-35): no currency symbol and a fixed two decimals until the currency of an installation is decided.
public final class MoneyFormat {

    private static final int DECIMALS = 2;
    // Typed spaces and the no-break spaces some languages group digits with.
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u202F]");

    private MoneyFormat() {}

    public static String format(Money money, Locale locale) {
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMinimumFractionDigits(DECIMALS);
        format.setMaximumFractionDigits(DECIMALS);
        return format.format(BigDecimal.valueOf(money.minor(), DECIMALS));
    }

    /**
     * Reads an amount typed in the selected language, the counterpart of {@link #format}: grouping is optional and
     * spaces are ignored. Where the language groups with something else than a point, a point is also taken as the
     * decimal separator, as the numeric keypad may type one.
     *
     * @return empty for blank text, text that is not a number, a negative amount and more than two decimals
     */
    public static Optional<Money> parse(String text, Locale locale) {
        if (text == null || !(NumberFormat.getNumberInstance(locale) instanceof DecimalFormat format)) {
            return Optional.empty();
        }
        String compact = SPACES.matcher(text).replaceAll("");
        DecimalFormatSymbols symbols = format.getDecimalFormatSymbols();
        if (symbols.getDecimalSeparator() != '.' && symbols.getGroupingSeparator() != '.') {
            compact = compact.replace('.', symbols.getDecimalSeparator());
        }
        format.setParseBigDecimal(true);
        var position = new ParsePosition(0);
        Number parsed = format.parse(compact, position);
        if (parsed == null || position.getIndex() != compact.length()) {
            return Optional.empty();
        }
        BigDecimal amount = (BigDecimal) parsed;
        if (amount.signum() < 0 || amount.stripTrailingZeros().scale() > DECIMALS) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Money(amount.movePointRight(DECIMALS).longValueExact()));
        } catch (ArithmeticException tooLarge) {
            return Optional.empty();
        }
    }
}

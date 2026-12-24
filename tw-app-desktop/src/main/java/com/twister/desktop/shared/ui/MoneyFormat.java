package com.twister.desktop.shared.ui;

import com.twister.domain.shared.Money;
import java.math.BigDecimal;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Amounts as text in the selected language: its digit grouping and decimal separator, always two decimals. */
// TODO(tw-35): no currency symbol and a fixed two decimals until the currency of an installation is decided.
public final class MoneyFormat {

    private static final int DECIMALS = 2;
    // Typed spaces and the no-break spaces some languages group digits with.
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u202F]");
    // A grouped number never starts with a zero: 0,500 is more likely a half than five hundred.
    private static final Pattern AMOUNT =
            Pattern.compile("(?<whole>[1-9]\\d{0,2}(?<grouping>\\D)\\d{3}(?:\\k<grouping>\\d{3})*|\\d*)"
                    + "(?:(?<mark>[.,])(?<decimals>\\d{1,2}))?");

    private MoneyFormat() {}

    public static String format(Money money, Locale locale) {
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMinimumFractionDigits(DECIMALS);
        format.setMaximumFractionDigits(DECIMALS);
        return format.format(BigDecimal.valueOf(money.minor(), DECIMALS));
    }

    /**
     * Reads a typed amount. A last point or comma with one or two digits after it is the decimal separator in every
     * language, as people type the one of their keypad or habit. Digits may be grouped by threes, with spaces or the
     * separator of the language, or with a point or comma that differs from the decimal separator. Anything else is
     * refused rather than guessed: {@code 12,50} read as 1250 would be stored as a price a hundred times too high.
     *
     * @return empty for blank text, text that is not a number, a negative amount, misplaced separators, more than two
     *     decimals and an amount too large for {@link Money}
     */
    public static Optional<Money> parse(String text, Locale locale) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher amount = AMOUNT.matcher(SPACES.matcher(text.strip()).replaceAll(" "));
        if (!amount.matches() || amount.end() == 0) {
            return Optional.empty();
        }
        String mark = amount.group("mark");
        String grouping = amount.group("grouping");
        if (grouping != null && !groups(grouping, mark, locale)) {
            return Optional.empty();
        }
        String whole = amount.group("whole");
        String digits = grouping == null ? whole : whole.replace(grouping, "");
        String decimals = mark == null ? "" : amount.group("decimals");
        try {
            var typed = new BigDecimal("0" + digits + "." + decimals + "0");
            return Optional.of(new Money(typed.movePointRight(DECIMALS).longValueExact()));
        } catch (ArithmeticException tooLarge) {
            return Optional.empty();
        }
    }

    private static boolean groups(String separator, String mark, Locale locale) {
        if (separator.equals(mark)) {
            return false;
        }
        if (separator.equals(" ")) {
            return true;
        }
        boolean pointOrComma = separator.equals(".") || separator.equals(",");
        return mark != null && pointOrComma
                || separator.equals(
                        String.valueOf(DecimalFormatSymbols.getInstance(locale).getGroupingSeparator()));
    }
}

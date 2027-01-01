package com.twister.workflow.shared;

import com.twister.domain.shared.Money;
import java.math.BigDecimal;

/**
 * Prices of the price list and the spares: use cases take and return {@link Money}, the Lombok reference classes still
 * keep a {@link BigDecimal}.
 */
public final class Prices {

    private Prices() {}

    public static BigDecimal toDecimal(Money money) {
        return BigDecimal.valueOf(money.minor(), Money.DECIMALS);
    }

    /** {@code null} for a reference stored without a price. */
    public static Money toMoney(BigDecimal price) {
        return price == null
                ? null
                : new Money(price.movePointRight(Money.DECIMALS).longValueExact());
    }
}

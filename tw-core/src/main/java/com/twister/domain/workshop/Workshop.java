package com.twister.domain.workshop;

import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import java.util.Currency;

/**
 * The workshop's details and print settings, kept once per installation. Until the owner saves them the workshop is
 * {@link #notSetUp()}: no details, documents on {@link PaperFormat#A4}.
 *
 * @param details {@code null} until the owner first saves them
 * @param currency what every amount is in, named on documents that show amounts; it never converts anything
 *     (tw-docs/adr/0012). {@code null} until the owner chooses one
 * @param version {@code 0} while nothing is stored; each save raises it by one
 */
public record Workshop(WorkshopDetails details, PaperFormat paperFormat, Currency currency, long version) {

    /**
     * @throws DomainException {@code workshop.paperFormat.missing} without a paper format, {@code
     *     workshop.currency.decimals} for a currency that is not {@link #supports supported}
     */
    public Workshop {
        if (paperFormat == null) {
            throw new DomainException("workshop.paperFormat.missing");
        }
        if (currency != null && !supports(currency)) {
            throw new DomainException("workshop.currency.decimals");
        }
    }

    /** Whether amounts can be in this currency: {@link Money} always has two decimals. */
    public static boolean supports(Currency currency) {
        return currency.getDefaultFractionDigits() == Money.DECIMALS;
    }

    /** What a new installation has before the owner fills anything in. */
    public static Workshop notSetUp() {
        return new Workshop(null, PaperFormat.A4, null, 0);
    }

    /** Whether the owner has saved the details, so documents can name the workshop. */
    public boolean isSetUp() {
        return details != null;
    }
}

package com.twister.domain.shared;

/**
 * A non-negative amount in minor units (for example cents), stored as an integer because SQLite has no exact decimal
 * type (tw-docs/adr/0009). It carries no currency: every amount is in the one currency of the installation
 * (tw-docs/adr/0012).
 */
public record Money(long minor) implements Comparable<Money> {

    /** The digits of a minor unit, the same for every currency an installation may have. */
    public static final int DECIMALS = 2;

    public static final Money ZERO = new Money(0);

    /**
     * The most a price may be and an order may come to, ten billion in whole units: far beyond any workshop, and sums
     * over many orders still fit.
     */
    public static final Money LIMIT = new Money(1_000_000_000_000L);

    public Money {
        if (minor < 0) {
            throw new DomainException("money.negative", minor);
        }
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(minor, other.minor));
    }

    public Money times(int quantity) {
        return new Money(Math.multiplyExact(minor, quantity));
    }

    /**
     * This amount, for one that is about to be stored.
     *
     * @throws DomainException {@code money.tooLarge} beyond {@link #LIMIT}
     */
    public Money withinLimit() {
        if (LIMIT.isLessThan(this)) {
            throw new DomainException("money.tooLarge", minor);
        }
        return this;
    }

    public boolean isLessThan(Money other) {
        return minor < other.minor;
    }

    @Override
    public int compareTo(Money other) {
        return Long.compare(minor, other.minor);
    }
}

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

    public boolean isLessThan(Money other) {
        return minor < other.minor;
    }

    @Override
    public int compareTo(Money other) {
        return Long.compare(minor, other.minor);
    }
}

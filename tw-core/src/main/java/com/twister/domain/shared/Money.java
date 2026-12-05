package com.twister.domain.shared;

/**
 * A non-negative amount in minor units (for example cents), stored as an integer because SQLite has no exact decimal
 * type (see tw-docs/adr/0009).
 */
// TODO(discuss): currency and the number of decimals are postponed (open question 7a), so amounts carry no currency.
public record Money(long minor) implements Comparable<Money> {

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

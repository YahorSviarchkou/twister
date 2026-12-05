package com.twister.domain.order;

import com.twister.domain.shared.DomainException;

/** The number printed on the receipt and the tag, for example {@code 2026-0142}; the sequence restarts every year. */
public record OrderNumber(int year, int sequence) {

    public OrderNumber {
        if (sequence < 1) {
            throw new DomainException("order.number.invalid", year, sequence);
        }
    }

    @Override
    public String toString() {
        return "%d-%04d".formatted(year, sequence);
    }
}

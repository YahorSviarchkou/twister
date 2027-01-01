package com.twister.domain.order;

import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import java.util.Objects;

/**
 * A spare part used by a work item.
 *
 * @param spareId the part in the stock reference
 * @param unitPrice the price when the part was added; later price list changes do not touch the order
 */
public record PartLine(long spareId, int quantity, Money unitPrice) {

    /** The most of one part a new work item may take; a stored one is read whatever it has. */
    public static final int MAX_QUANTITY = 10_000;

    public PartLine {
        if (quantity < 1) {
            throw new DomainException("workItem.part.quantity", quantity);
        }
        Objects.requireNonNull(unitPrice, "unitPrice");
    }

    public Money total() {
        return unitPrice.times(quantity);
    }
}

package com.twister.workflow.stock;

import com.twister.domain.shared.Money;

/**
 * The owner corrects a spare. Every detail here is replaced, by the same rules as {@link AddSpare}; details this form
 * does not show, such as the model or SKU, stay.
 *
 * @param version of the spare the owner saw, see {@link SpareRow#version()}
 * @param count the stock the owner entered, {@code null} if they left it alone: then it stays as repairs made it
 */
public record ChangeSpare(
        long id, long version, String name, Long typeId, Long brandId, String description, Money price, Count count) {

    /**
     * A new count.
     *
     * @param stockQuantity how many are on the shelf, not negative
     * @param seen the stock the owner saw while entering it; if a repair has changed it since, the count is refused
     *     with {@link StaleStockException}
     */
    public record Count(int stockQuantity, int seen) {}
}

package com.twister.workflow.stock;

import com.twister.domain.shared.Money;

/**
 * The owner corrects a spare. Every detail here is replaced, by the same rules as {@link AddSpare}; details this form
 * does not show, such as the model or SKU, stay.
 *
 * @param stockQuantity the counted stock; the same as {@code seenStockQuantity} if the owner did not count
 * @param seenStockQuantity the stock the form showed. A repair may have changed it since: then a count that stayed the
 *     same leaves the stock alone, and a new one is refused with {@link StaleStockException}.
 */
public record ChangeSpare(
        long id,
        String name,
        Long typeId,
        Long brandId,
        String description,
        Money price,
        int stockQuantity,
        int seenStockQuantity) {}

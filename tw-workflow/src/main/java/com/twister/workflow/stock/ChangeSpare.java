package com.twister.workflow.stock;

import com.twister.domain.shared.Money;

/**
 * The owner corrects a spare. Every detail here is replaced, by the same rules as {@link AddSpare}; details this form
 * does not show, such as the model or SKU, stay.
 *
 * @param stockQuantity the counted stock; goods-in and write-offs are separate use cases to come
 */
public record ChangeSpare(
        long id, String name, Long typeId, Long brandId, String description, Money price, int stockQuantity) {}

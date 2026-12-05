package com.twister.workflow.stock;

import com.twister.domain.shared.Money;

/**
 * The owner adds a spare the workshop keeps.
 *
 * @param name required and unique, ignoring case
 * @param typeId {@code null} for no type; the same for the brand. A new type or brand is added first with
 *     {@link AddSpareType} or {@link AddSpareBrand}.
 * @param description may be blank
 * @param price required, per piece; zero is allowed
 * @param stockQuantity how many are on the shelf now, not negative
 */
public record AddSpare(String name, Long typeId, Long brandId, String description, Money price, int stockQuantity) {}

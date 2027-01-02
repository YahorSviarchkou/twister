package com.twister.workflow.stock;

import com.twister.domain.reference.Spare;
import com.twister.domain.shared.Money;
import com.twister.workflow.shared.Prices;

/**
 * A spare of the workshop with its stock, flat for a list.
 *
 * @param type {@code null} if not given; the same for brand and description
 * @param price {@code null} for a spare stored without one
 * @param stockQuantity how many are on the shelf, zero if never counted
 * @param retired whether the workshop no longer offers it
 * @param version to change the spare by, see {@link ChangeSpare}; a repair that moves the stock leaves it as it is
 */
public record SpareRow(
        long id,
        String name,
        SpareChoice type,
        SpareChoice brand,
        String description,
        Money price,
        int stockQuantity,
        boolean retired,
        long version) {

    static SpareRow of(Spare spare) {
        return new SpareRow(
                spare.getId(),
                spare.getName(),
                SpareChoice.of(spare.getType()),
                SpareChoice.of(spare.getBrand()),
                spare.getDescription(),
                Prices.toMoney(spare.getPrice()),
                stockOf(spare),
                spare.isRetired(),
                spare.getVersion());
    }

    static int stockOf(Spare spare) {
        return spare.getWarehouseQuantity() == null ? 0 : spare.getWarehouseQuantity();
    }
}

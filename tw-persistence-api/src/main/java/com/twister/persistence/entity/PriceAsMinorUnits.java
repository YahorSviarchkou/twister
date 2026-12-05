package com.twister.persistence.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.math.BigDecimal;

/**
 * Stores a price of the reference data in minor units, as all money is stored (tw-docs/adr/0009). A price with a
 * fraction of a minor unit is rejected rather than rounded.
 */
// TODO(tw-35): two decimals are assumed until the currency and its number of decimals are decided.
@Converter
public class PriceAsMinorUnits implements AttributeConverter<BigDecimal, Long> {

    private static final int DECIMALS = 2;

    @Override
    public Long convertToDatabaseColumn(BigDecimal attribute) {
        return attribute == null ? null : attribute.movePointRight(DECIMALS).longValueExact();
    }

    @Override
    public BigDecimal convertToEntityAttribute(Long dbData) {
        return dbData == null ? null : BigDecimal.valueOf(dbData, DECIMALS);
    }
}

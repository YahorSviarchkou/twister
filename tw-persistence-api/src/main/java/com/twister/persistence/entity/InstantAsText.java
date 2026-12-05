package com.twister.persistence.entity;

import com.twister.persistence.shared.StoredInstants;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.time.Instant;

/** Stores every {@link Instant} of the entities as text, see {@link StoredInstants}. */
@Converter(autoApply = true)
public class InstantAsText implements AttributeConverter<Instant, String> {

    @Override
    public String convertToDatabaseColumn(Instant attribute) {
        return StoredInstants.format(attribute);
    }

    @Override
    public Instant convertToEntityAttribute(String dbData) {
        return StoredInstants.parse(dbData);
    }
}

package com.twister.persistence.entity.reference;

import com.twister.persistence.entity.PriceAsMinorUnits;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@Table(name = "service_types")
@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class ServiceTypeEntity extends ReferenceEntity {

    @Convert(converter = PriceAsMinorUnits.class)
    private BigDecimal price;

    private boolean retired;

    /** Counts the writes. */
    @Version
    private Long version;
}

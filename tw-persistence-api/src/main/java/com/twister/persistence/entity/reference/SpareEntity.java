package com.twister.persistence.entity.reference;

import com.twister.persistence.entity.PriceAsMinorUnits;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@Table(name = "spares")
@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class SpareEntity extends CompositeReferenceEntity<SpareTypeEntity, SpareBrandEntity> {

    private String material;

    private Integer warehouseQuantity;

    @Convert(converter = PriceAsMinorUnits.class)
    private BigDecimal price;

    private boolean retired;
}

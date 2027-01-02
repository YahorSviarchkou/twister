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
import org.hibernate.annotations.OptimisticLock;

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

    // Repairs move the stock all day; that must not make the details an owner is editing out of date.
    @OptimisticLock(excluded = true)
    private Integer warehouseQuantity;

    @Convert(converter = PriceAsMinorUnits.class)
    private BigDecimal price;

    private boolean retired;

    /** Counts the writes of everything but the stock. */
    @Version
    private Long version;
}

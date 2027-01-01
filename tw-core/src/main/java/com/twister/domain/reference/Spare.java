package com.twister.domain.reference;

import java.math.BigDecimal;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@SuperBuilder(toBuilder = true)
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class Spare extends CompositeReference<SpareType, SpareBrand> {

    // TODO(tw-36): which vehicle types a spare fits was dropped with the move to the vehicle package (stock must
    // not import it, tw-docs/adr/0005); bring it back on the vehicle side.

    private String material;
    private Integer warehouseQuantity;
    private BigDecimal price;

    // Written out: Lombok in this module may only shrink (ArchitectureTest).
    private boolean retired;

    /** No longer offered: kept for past orders, left out of what staff pick from. */
    public boolean isRetired() {
        return retired;
    }

    public void setRetired(boolean retired) {
        this.retired = retired;
    }

    public abstract static class SpareBuilder<C extends Spare, B extends SpareBuilder<C, B>>
            extends CompositeReferenceBuilder<SpareType, SpareBrand, C, B> {

        private boolean retired;

        public B retired(boolean retired) {
            this.retired = retired;
            return self();
        }
    }
}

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
public class ServiceType extends Reference {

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

    public abstract static class ServiceTypeBuilder<C extends ServiceType, B extends ServiceTypeBuilder<C, B>>
            extends ReferenceBuilder<C, B> {

        private boolean retired;

        public B retired(boolean retired) {
            this.retired = retired;
            return self();
        }
    }
}

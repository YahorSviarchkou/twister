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

    private long version;

    /** No longer offered: kept for past orders, left out of what staff pick from. */
    public boolean isRetired() {
        return retired;
    }

    public void setRetired(boolean retired) {
        this.retired = retired;
    }

    /**
     * The number of stored changes this copy was read after, zero for one not stored yet; storage refuses a copy
     * that is out of date.
     */
    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }

    public abstract static class ServiceTypeBuilder<C extends ServiceType, B extends ServiceTypeBuilder<C, B>>
            extends ReferenceBuilder<C, B> {

        private boolean retired;
        private long version;

        public B retired(boolean retired) {
            this.retired = retired;
            return self();
        }

        public B version(long version) {
            this.version = version;
            return self();
        }
    }
}

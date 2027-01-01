package com.twister.workflow.dao.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.reference.Spare;
import com.twister.payload.SpareFilter;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * The {@link SpareDao} contract. Every implementation extends this class, so the in-memory fake the scenarios run on
 * and the storage adapter behave the same.
 */
public abstract class SpareDaoContract {

    private static final SpareFilter ALL = SpareFilter.builder().build();

    /** A new, empty store for each test. */
    protected abstract SpareDao spares();

    @Test
    void aNewSpareGetsAnIdAndIsFoundAsSaved() {
        SpareDao spares = spares();

        Spare saved = spares.save(spare("Brake pads", "Organic"));

        assertThat(saved.getId()).isNotNull();
        assertThat(spares.findById(saved.getId())).hasValueSatisfying(found -> {
            assertThat(found.getName()).isEqualTo("Brake pads");
            assertThat(found.getPrice()).isEqualByComparingTo("12.50");
            assertThat(found.getWarehouseQuantity()).isEqualTo(5);
        });
        assertThat(spares.findById(saved.getId() + 1)).isEmpty();
    }

    @Test
    void findsByFilterSortedByName() {
        SpareDao spares = spares();
        spares.save(spare("Chain", "Steel"));
        spares.save(spare("Brake pads", "Organic"));
        spares.save(spare("Brake disc", "Steel"));

        assertThat(spares.find(ALL)).extracting(Spare::getName).containsExactly("Brake disc", "Brake pads", "Chain");
        assertThat(spares.find(SpareFilter.builder().material("steel").build()))
                .extracting(Spare::getName)
                .containsExactly("Brake disc", "Chain");
        assertThat(spares.find(
                        SpareFilter.builder().name("BRAKE").material("organic").build()))
                .extracting(Spare::getName)
                .containsExactly("Brake pads");
    }

    @Test
    void aChangeIsStoredOnlyByASave() {
        SpareDao spares = spares();
        Spare saved = spares.save(spare("Chain", "Steel"));

        saved.setWarehouseQuantity(1);
        spares.find(ALL).getFirst().setWarehouseQuantity(2);
        assertThat(spares.find(ALL)).extracting(Spare::getWarehouseQuantity).containsExactly(5);

        spares.save(saved);
        assertThat(spares.find(ALL)).extracting(Spare::getWarehouseQuantity).containsExactly(1);
    }

    @Test
    void aNameIsStoredOnce() {
        SpareDao spares = spares();
        spares.save(spare("Chain", "Steel"));

        assertThatThrownBy(() -> spares.save(spare("Chain", "Titanium"))).isInstanceOf(RuntimeException.class);

        assertThat(spares.find(ALL)).hasSize(1);
    }

    private static Spare spare(String name, String material) {
        return Spare.builder()
                .name(name)
                .material(material)
                .price(new BigDecimal("12.50"))
                .warehouseQuantity(5)
                .build();
    }

    @Test
    void keepsWhatIsNoLongerOffered() {
        SpareDao spares = spares();
        Spare saved = spares.save(spare("Brake pads", "Organic"));
        assertThat(spares.findById(saved.getId()).orElseThrow().isRetired()).isFalse();

        saved.setRetired(true);
        spares.save(saved);

        assertThat(spares.findById(saved.getId()).orElseThrow().isRetired()).isTrue();
    }
}

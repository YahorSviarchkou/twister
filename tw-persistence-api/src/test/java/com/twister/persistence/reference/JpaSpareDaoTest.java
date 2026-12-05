package com.twister.persistence.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.reference.Reference;
import com.twister.domain.reference.Spare;
import com.twister.domain.reference.SpareBrand;
import com.twister.domain.reference.SpareType;
import com.twister.payload.SpareFilter;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.dao.reference.SpareDao;
import java.math.BigDecimal;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Without a test transaction, so every read goes to the file. */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaSpareDaoTest {

    @Autowired
    private SpareDao spares;

    @Autowired
    private ReferenceDao<SpareType> types;

    @Autowired
    private ReferenceDao<SpareBrand> brands;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void emptyTables() {
        SqliteTables.clear(dataSource);
    }

    @Test
    void savedSpareIsFoundWithItsPriceAndStock() {
        Spare saved = spares.save(spare("Brake pads", "Organic", "12.50"));

        assertThat(spares.findById(saved.getId())).hasValueSatisfying(found -> {
            assertThat(found.getPrice()).isEqualTo(new BigDecimal("12.50"));
            assertThat(found.getWarehouseQuantity()).isEqualTo(5);
        });
        assertThat(spares.findByName("Brake pads")).map(Spare::getId).contains(saved.getId());
    }

    // The spare use cases change a copy of the stored spare and save it over the row.
    @Test
    void changedCopyReplacesTheRowAndKeepsItsCreation() {
        SpareType chains = types.save(SpareType.builder().name("Chains").build());
        SpareBrand kmc = brands.save(SpareBrand.builder().name("KMC").build());
        Spare saved = spares.save(spare("Chain", "Steel", "20.00").toBuilder()
                .type(chains)
                .brand(kmc)
                .sku("X9")
                .build());

        spares.save(saved.toBuilder()
                .name("Chain X9")
                .brand(null)
                .price(new BigDecimal("21.50"))
                .warehouseQuantity(0)
                .build());

        assertThat(spares.find(SpareFilter.builder().build())).singleElement().satisfies(found -> {
            assertThat(found.getName()).isEqualTo("Chain X9");
            assertThat(found.getType().getName()).isEqualTo("Chains");
            assertThat(found.getBrand()).isNull();
            assertThat(found.getSku()).isEqualTo("X9");
            assertThat(found.getPrice()).isEqualTo(new BigDecimal("21.50"));
            assertThat(found.getWarehouseQuantity()).isZero();
            assertThat(found.getCreatedAt()).isEqualTo(saved.getCreatedAt());
        });
    }

    @Test
    void findsByFilterSortedByName() {
        spares.save(spare("Chain", "Steel", "20.00"));
        spares.save(spare("Brake pads", "Organic", "12.50"));
        spares.save(spare("Brake disc", "Steel", "35.00"));

        assertThat(spares.find(SpareFilter.builder().material("steel").build()))
                .extracting(Reference::getName)
                .containsExactly("Brake disc", "Chain");
        assertThat(spares.find(SpareFilter.builder().build())).hasSize(3);
    }

    @Test
    void priceWithAFractionOfACentIsRejected() {
        assertThatThrownBy(() -> spares.save(spare("Bolt", "Steel", "0.125"))).isInstanceOf(RuntimeException.class);

        assertThat(spares.findByName("Bolt")).isEmpty();
    }

    private static Spare spare(String name, String material, String price) {
        return Spare.builder()
                .name(name)
                .material(material)
                .price(new BigDecimal(price))
                .warehouseQuantity(5)
                .build();
    }
}

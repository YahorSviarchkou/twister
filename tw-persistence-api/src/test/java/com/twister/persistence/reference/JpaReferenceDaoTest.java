package com.twister.persistence.reference;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.reference.Country;
import com.twister.domain.reference.Reference;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.vehicle.VehicleType;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.dao.reference.ReferenceDaoContract;
import java.math.BigDecimal;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Without a test transaction, so every read goes to the file. */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaReferenceDaoTest extends ReferenceDaoContract {

    @Autowired
    private ReferenceDao<Country> countries;

    @Autowired
    private ReferenceDao<VehicleType> vehicleTypes;

    @Autowired
    private ReferenceDao<ServiceType> serviceTypes;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void emptyTables() {
        SqliteTables.clear(dataSource);
    }

    @Override
    protected ReferenceDao<ServiceType> references() {
        return serviceTypes;
    }

    @Test
    void eachKindOfReferenceHasItsOwnTable() {
        Country belarus = new Country();
        belarus.setName("BELARUS");

        countries.save(belarus);

        assertThat(countries.findAll()).extracting(Reference::getName).containsExactly("BELARUS");
        assertThat(vehicleTypes.findAll()).isEmpty();
    }

    @Test
    void storesThePriceInMinorUnits() {
        ServiceType saved = serviceTypes.save(serviceType("CHAIN", new BigDecimal("30.50")));

        assertThat(new JdbcTemplate(dataSource)
                        .queryForObject("SELECT price FROM service_types WHERE id = ?", Long.class, saved.getId()))
                .isEqualTo(3050L);
        assertThat(serviceTypes.findById(saved.getId()))
                .map(ServiceType::getPrice)
                .contains(new BigDecimal("30.50"));
    }

    private static ServiceType serviceType(String name, BigDecimal price) {
        return ServiceType.builder().name(name).price(price).build();
    }
}

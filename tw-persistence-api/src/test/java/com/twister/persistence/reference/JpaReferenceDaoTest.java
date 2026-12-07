package com.twister.persistence.reference;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.reference.Country;
import com.twister.domain.reference.Reference;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleType;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.dao.reference.ReferenceDao;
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
class JpaReferenceDaoTest {

    @Autowired
    private ReferenceDao<Country> countries;

    @Autowired
    private ReferenceDao<VehicleType> vehicleTypes;

    @Autowired
    private ReferenceDao<ServiceType> serviceTypes;

    @Autowired
    private ReferenceDao<VehicleBrand> vehicleBrands;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void emptyTables() {
        SqliteTables.clear(dataSource);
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
    void findsByPartOfTheNameInAnyCaseSortedByName() {
        serviceTypes.save(serviceType("OIL CHANGE", null));
        serviceTypes.save(serviceType("BRAKE OIL BLEEDING", null));
        serviceTypes.save(serviceType("TYRE CHANGE", null));

        assertThat(serviceTypes.findByNameContaining("oil"))
                .extracting(Reference::getName)
                .containsExactly("BRAKE OIL BLEEDING", "OIL CHANGE");
    }

    @Test
    void findsCyrillicNamesInAnyCaseWithYoAsYe() {
        serviceTypes.save(serviceType("Замена цепи", null));
        serviceTypes.save(serviceType("ЧИСТКА ЦЕПИ", null));
        serviceTypes.save(serviceType("Настройка тормозов", null));
        serviceTypes.save(serviceType("Смазка ёлочкой", null));

        assertThat(serviceTypes.findByNameContaining("цепи"))
                .extracting(Reference::getName)
                .containsExactly("Замена цепи", "ЧИСТКА ЦЕПИ");
        assertThat(serviceTypes.findByNameContaining("ТОРМОЗ"))
                .extracting(Reference::getName)
                .containsExactly("Настройка тормозов");
        assertThat(serviceTypes.findByNameContaining("ЕЛОЧ"))
                .extracting(Reference::getName)
                .containsExactly("Смазка ёлочкой");
    }

    @Test
    void findsVehicleBrandsByPartOfTheNameWithWildcardsTakenLiterally() {
        vehicleBrands.save(vehicleBrand("Стелс"));
        vehicleBrands.save(vehicleBrand("Forward_Ёж"));
        vehicleBrands.save(vehicleBrand("Forward 100%"));

        assertThat(vehicleBrands.findByNameContaining("СТЕЛС"))
                .extracting(Reference::getName)
                .containsExactly("Стелс");
        assertThat(vehicleBrands.findByNameContaining("d_еж"))
                .extracting(Reference::getName)
                .containsExactly("Forward_Ёж");
        assertThat(vehicleBrands.findByNameContaining("0%"))
                .extracting(Reference::getName)
                .containsExactly("Forward 100%");
        assertThat(vehicleBrands.findByNameContaining("FORWARD"))
                .extracting(Reference::getName)
                .containsExactly("Forward 100%", "Forward_Ёж");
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

    private static VehicleBrand vehicleBrand(String name) {
        VehicleBrand brand = new VehicleBrand();
        brand.setName(name);
        return brand;
    }
}

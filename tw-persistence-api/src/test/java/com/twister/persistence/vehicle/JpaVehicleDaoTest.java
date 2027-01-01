package com.twister.persistence.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleFilter;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.vehicle.VehicleType;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.persistence.entity.reference.TransportTypeEntity;
import com.twister.persistence.repository.reference.TransportTypeRepository;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.vehicle.VehicleDao;
import com.twister.workflow.vehicle.VehicleDaoContract;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Without a test transaction, so every read goes to the file. */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaVehicleDaoTest extends VehicleDaoContract {

    @Autowired
    private VehicleDao vehicles;

    @Autowired
    private CustomerDao customers;

    @Autowired
    private TransportTypeRepository types;

    @Autowired
    private DataSource dataSource;

    private CustomerId anna;
    private VehicleType bike;

    @BeforeEach
    void storeOwnerAndType() {
        SqliteTables.clear(dataSource);
        anna = customers
                .save(new Customer(CustomerId.newId(), "Petrova", "Anna", "Sergeevna", null, null))
                .id();
        bike = new VehicleType();
        bike.setName("BIKE");
        bike.setId(
                types.save(TransportTypeEntity.builder().name("BIKE").build()).getId());
    }

    @Override
    protected VehicleDao vehicles() {
        return vehicles;
    }

    @Override
    protected CustomerId owner() {
        return customers
                .save(new Customer(CustomerId.newId(), "Petrova", "Anna", null, null, null))
                .id();
    }

    @Override
    protected VehicleType type() {
        return bike;
    }

    @Test
    void savedVehicleIsFoundByIdAndName() {
        Vehicle saved = vehicles.save(vehicle(anna, "Anna's bike", "Urban-X"));

        assertThat(vehicles.findById(saved.id())).hasValueSatisfying(found -> {
            assertThat(found.owner()).isEqualTo(anna);
            assertThat(found.model()).isEqualTo("Urban-X");
            assertThat(found.type().getId()).isEqualTo(bike.getId());
            assertThat(found.type().getName()).isEqualTo("BIKE");
        });
        assertThat(vehicles.findByName("Anna's bike")).map(Vehicle::id).contains(saved.id());
        assertThat(vehicles.findByName("Someone's bike")).isEmpty();
    }

    @Test
    void changeKeepsTheRowAndCountsTheWrite() {
        Vehicle saved = vehicles.save(vehicle(anna, "Anna's bike", "Urban-X"));

        vehicles.save(
                new Vehicle(saved.id(), anna, "Anna's bike", "Red", "Urban-Y", 2024, bike, null, null, null, null));

        assertThat(vehicles.findById(saved.id())).map(Vehicle::model).contains("Urban-Y");
        assertThat(new JdbcTemplate(dataSource)
                        .queryForObject(
                                "SELECT version FROM vehicles WHERE id = ?",
                                Long.class,
                                saved.id().value().toString()))
                .isEqualTo(1L);
    }

    @Test
    void findsTheVehiclesOfOneOwner() {
        CustomerId oleg = customers
                .save(new Customer(CustomerId.newId(), "Orlov", "Oleg", "Ivanovich", null, null))
                .id();
        Vehicle annasBike = vehicles.save(vehicle(anna, "Anna's bike", "Urban-X"));
        Vehicle annasScooter = vehicles.save(vehicle(anna, "Anna's scooter", "Kick-1"));
        vehicles.save(vehicle(oleg, "Oleg's bike", "Trail-3"));

        assertThat(vehicles.find(new VehicleFilter(null, null, null, null, null, null, anna)))
                .map(Vehicle::id)
                .containsExactly(annasBike.id(), annasScooter.id());
    }

    @Test
    void vehicleOfAnUnknownCustomerIsRejected() {
        assertThatThrownBy(() -> vehicles.save(vehicle(CustomerId.newId(), "Lost bike", "Urban-X")))
                .isInstanceOf(DataAccessException.class);
    }

    private Vehicle vehicle(CustomerId owner, String name, String model) {
        return new Vehicle(VehicleId.newId(), owner, name, null, model, null, bike, null, null, null, null);
    }
}

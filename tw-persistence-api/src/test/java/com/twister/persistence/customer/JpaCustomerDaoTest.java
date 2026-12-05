package com.twister.persistence.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerFilter;
import com.twister.domain.customer.CustomerId;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.dao.CustomerDao;
import java.util.Map;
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
class JpaCustomerDaoTest {

    @Autowired
    private CustomerDao customers;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void emptyTables() {
        SqliteTables.clear(dataSource);
    }

    @Test
    void savedCustomerIsFoundAsSaved() {
        var anna = customer("Petrova", "Anna");

        customers.save(anna);

        assertThat(customers.findById(anna.id())).contains(anna);
    }

    @Test
    void changeKeepsTheCreationAndCountsTheWrite() {
        var anna = customer("Petrova", "Anna");
        customers.save(anna);
        Map<String, Object> created = row(anna.id());

        customers.save(new Customer(anna.id(), "Ivanova", "Anna", "Sergeevna", "+375 29 000", "anna@example.com"));

        Map<String, Object> changed = row(anna.id());
        assertThat(changed.get("surname")).isEqualTo("Ivanova");
        assertThat(changed.get("email")).isEqualTo("anna@example.com");
        assertThat(changed.get("created_at")).isEqualTo(created.get("created_at"));
        assertThat(changed.get("version")).isEqualTo(((Number) created.get("version")).intValue() + 1);
        assertThat(changed.get("updated_at")).isNotNull();
    }

    @Test
    void findsByFilterSortedBySurnameUpToTheLimit() {
        var petrova = customers.save(customer("Petrova", "Anna"));
        var orlova = customers.save(customer("Orlova", "Maria"));
        var smirnov = customers.save(customer("Smirnov", "Alex"));

        assertThat(customers.find(new CustomerFilter("OVA", null), 10)).containsExactly(orlova, petrova);
        assertThat(customers.find(new CustomerFilter(null, null), 10)).containsExactly(orlova, petrova, smirnov);
        assertThat(customers.find(new CustomerFilter(null, null), 2)).containsExactly(orlova, petrova);
    }

    @Test
    void customerWithoutPatronymicIsStored() {
        var anna = new Customer(CustomerId.newId(), "Petrova", "Anna", null, "+375291234567", null);

        customers.save(anna);

        assertThat(customers.findById(anna.id())).contains(anna);
        assertThat(customers.find(new CustomerFilter(null, "29123"), 10)).containsExactly(anna);
    }

    @Test
    void deletedCustomerIsGone() {
        var anna = customers.save(customer("Petrova", "Anna"));

        customers.deleteById(anna.id());

        assertThat(customers.findById(anna.id())).isEmpty();
    }

    private Map<String, Object> row(CustomerId id) {
        return new JdbcTemplate(dataSource)
                .queryForMap("SELECT * FROM customers WHERE id = ?", id.value().toString());
    }

    private static Customer customer(String surname, String name) {
        return new Customer(CustomerId.newId(), surname, name, "Sergeevna", null, null);
    }
}

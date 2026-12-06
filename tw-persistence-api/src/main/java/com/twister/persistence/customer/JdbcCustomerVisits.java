package com.twister.persistence.customer;

import com.twister.domain.customer.CustomerId;
import com.twister.persistence.shared.StoredInstants;
import com.twister.workflow.customer.CustomerVisits;
import com.twister.workflow.customer.Visits;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link CustomerVisits} from the order tables of {@code V5__repair_orders.sql}, read with plain SQL so that customer
 * code does not depend on the order model. A visit is an acceptance or a handover: the customer brought or took a
 * vehicle.
 */
public class JdbcCustomerVisits implements CustomerVisits {

    /**
     * The status changes that are visits, {@code h}, with their orders, {@code o}. {@link JpaCustomerDao} sorts
     * customers by the same visits.
     */
    static final String VISITS = " FROM repair_orders o JOIN order_status_changes h ON h.order_id = o.id"
            + " AND h.to_status IN ('ACCEPTED', 'HANDED_OVER')";

    private final JdbcClient jdbc;

    public JdbcCustomerVisits(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<CustomerId, Visits> forCustomers(Collection<CustomerId> customers) {
        Map<CustomerId, Visits> visits = new HashMap<>();
        if (customers.isEmpty()) {
            return visits;
        }
        // Every order starts with its acceptance, so the join keeps every order for the count.
        jdbc.sql("SELECT o.customer_id, count(DISTINCT o.id) AS orders, max(h.changed_at) AS last_visit" + VISITS
                        + " WHERE o.customer_id IN (:customers) GROUP BY o.customer_id")
                .param(
                        "customers",
                        customers.stream().map(id -> id.value().toString()).toList())
                .query((row, number) -> visits.put(
                        new CustomerId(UUID.fromString(row.getString("customer_id"))),
                        new Visits(row.getInt("orders"), StoredInstants.parse(row.getString("last_visit")))))
                .list();
        return visits;
    }
}

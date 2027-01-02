package com.twister.persistence;

import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Empties the tables of the shared test file for tests that run without a rolled-back transaction. Children go before
 * their parents, so the foreign keys never block a delete, whichever test class left rows behind.
 */
public final class SqliteTables {

    private static final List<String> CHILDREN_FIRST = List.of(
            "stock_movements",
            "work_item_status_changes",
            "work_item_parts",
            "work_items",
            "order_status_changes",
            "order_activities",
            "order_payments",
            "repair_orders",
            "order_number_sequences",
            "vehicles",
            "customers",
            "spares",
            "service_types",
            "vehicle_types",
            "vehicle_brands",
            "spare_types",
            "spare_brands",
            "countries",
            "access_events",
            "access_notice_reads",
            "user_account_roles",
            "user_accounts",
            "access_settings",
            "workshop_settings");

    private SqliteTables() {}

    public static void clear(DataSource dataSource) {
        var jdbc = new JdbcTemplate(dataSource);
        var existing = jdbc.queryForList("SELECT name FROM sqlite_schema WHERE type = 'table'", String.class);
        CHILDREN_FIRST.stream().filter(existing::contains).forEach(table -> jdbc.update("DELETE FROM " + table));
    }
}

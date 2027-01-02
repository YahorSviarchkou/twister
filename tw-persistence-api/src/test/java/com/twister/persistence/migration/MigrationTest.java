package com.twister.persistence.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItem;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import com.twister.persistence.SqliteTestDatabase;
import com.twister.persistence.access.JdbcAccessEvents;
import com.twister.persistence.access.JdbcAccessSettings;
import com.twister.persistence.order.JdbcOrderRepository;
import com.twister.workflow.access.AccessEvent;
import com.twister.workflow.access.AccessEventKind;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** The production migrations on a real SQLite file, see tw-docs/adr/0009. */
class MigrationTest {

    @TempDir
    Path temporaryFolder;

    private String url;

    @BeforeEach
    void createDataFolder() throws IOException {
        // Like a Windows profile folder: a space and a letter outside ASCII.
        var dataFolder = Files.createDirectory(temporaryFolder.resolve("René Workshop"));
        url = SqliteTestDatabase.url(dataFolder.resolve("twister.db"));
    }

    @Test
    void migratesAnEmptyFileFromTheBaseline() throws SQLException {
        flyway().migrate();

        assertThat(query("SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank"))
                .startsWith("1");
        assertThat(query("SELECT name FROM pragma_table_list WHERE type = 'table'"))
                .contains("app_meta");
    }

    @Test
    void createsOnlyStrictTables() throws SQLException {
        flyway().migrate();

        var notStrict = query("SELECT name FROM pragma_table_list"
                + " WHERE type = 'table' AND strict = 0 AND name NOT LIKE 'sqlite_%'");

        // Flyway's own table is the only exception.
        assertThat(notStrict).containsExactly("flyway_schema_history");
    }

    @Test
    void userAccountsAcceptOnlyKnownRolesOfStoredAccounts() throws SQLException {
        flyway().migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO user_accounts (id, display_name, pin_hash, active, version)"
                    + " VALUES ('a1', 'Anna', '{bcrypt}x', 1, 1)");
            statement.executeUpdate("INSERT INTO user_account_roles (user_id, role) VALUES ('a1', 'OWNER')");

            assertThatThrownBy(() -> statement.executeUpdate(
                            "INSERT INTO user_account_roles (user_id, role) VALUES ('a1', 'ADMIN')"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate(
                            "INSERT INTO user_account_roles (user_id, role) VALUES ('nobody', 'MECHANIC')"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO user_accounts"
                            + " (id, display_name, pin_hash, active, version) VALUES ('a2', 'Oleg', 'x', 2, 1)"))
                    .isInstanceOf(SQLException.class);
        }

        assertThat(query("SELECT role FROM user_account_roles")).containsExactly("OWNER");
    }

    @Test
    void existingV11AccountsKeepTheirPinsAndStartWithoutRecoveryCodes() throws SQLException {
        flyway("11").migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO user_accounts (id, display_name, pin_hash, active, version)
                    VALUES ('a1', 'Anna', '{bcrypt}x', 1, 3), ('a2', 'Oleg', '{bcrypt}y', 0, 2)
                    """);
            statement.executeUpdate("""
                    INSERT INTO user_account_roles (user_id, role) VALUES ('a1', 'OWNER'), ('a2', 'MECHANIC')
                    """);
        }

        flyway().migrate();

        assertThat(query("""
                SELECT id || ':' || pin_hash || ':' || active || ':' || version || ':' || recovery_code_saved
                FROM user_accounts WHERE recovery_code_hash IS NULL ORDER BY id
                """)).containsExactly("a1:{bcrypt}x:1:3:0", "a2:{bcrypt}y:0:2:0");
        assertThat(query("SELECT role FROM user_account_roles ORDER BY user_id"))
                .containsExactly("OWNER", "MECHANIC");
        assertThat(query("SELECT id FROM access_events")).isEmpty();
        assertThat(query("SELECT user_id FROM access_notice_reads")).containsExactly("a1");

        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            assertThatThrownBy(() ->
                            statement.executeUpdate("UPDATE user_accounts SET recovery_code_saved = 2 WHERE id = 'a1'"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("""
                            INSERT INTO access_events (id, seq, kind, subject_id, actor_id, at)
                            VALUES ('e1', 1, 'UNKNOWN', 'a1', 'a1', '2026-12-05T10:00:00.000000000Z')
                            """)).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("""
                            INSERT INTO access_events (id, seq, kind, subject_id, actor_id, at)
                            VALUES ('e2', 1, 'OWNER_PIN_RESET', 'a1', 'missing', '2026-12-05T10:00:00.000000000Z')
                            """)).isInstanceOf(SQLException.class);
            statement.executeUpdate("""
                    INSERT INTO access_events (id, seq, kind, subject_id, actor_id, at)
                    VALUES ('e3', 1, 'OWNER_PIN_RESET', 'a1', 'a1', '2026-12-05T10:00:00.000000000Z')
                    """);
            assertThatThrownBy(() -> statement.executeUpdate("""
                            INSERT INTO access_events (id, seq, kind, subject_id, actor_id, at)
                            VALUES ('e4', 1, 'OWNER_PIN_RESET', 'a1', 'a1', '2026-12-05T10:00:00.000000000Z')
                            """))
                    .as("seq is unique")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("""
                            INSERT INTO access_notice_reads (user_id, seen_seq)
                            VALUES ('missing', 0)
                            """)).isInstanceOf(SQLException.class);
        }
    }

    @Test
    void ownersFromBeforeV13SeeAccessNoticesAfterTheNewestStoredEvent() throws SQLException {
        var owner = UUID.randomUUID();
        var recovered = UUID.randomUUID();
        var inactiveOwner = UUID.randomUUID();
        var mechanic = UUID.randomUUID();
        flyway("12").migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO user_accounts (id, display_name, pin_hash, active, version) VALUES"
                    + " ('%s', 'Anna', 'x', 1, 1), ('%s', 'Oleg', 'x', 1, 1), ('%s', 'Ivan', 'x', 0, 1),"
                            .formatted(owner, recovered, inactiveOwner)
                    + " ('%s', 'Petr', 'x', 1, 1)".formatted(mechanic));
            statement.executeUpdate(
                    "INSERT INTO user_account_roles (user_id, role) VALUES ('%s', 'OWNER'),".formatted(owner)
                            + " ('%s', 'OWNER'), ('%s', 'OWNER'), ('%s', 'MECHANIC')"
                                    .formatted(recovered, inactiveOwner, mechanic));
            statement.executeUpdate("INSERT INTO access_events (id, seq, kind, subject_id, actor_id, at)"
                    + " VALUES ('%s', 7, 'OWNER_PIN_RESET', '%s', '%s', '2026-12-05T10:00:00.000000000Z')"
                            .formatted(UUID.randomUUID(), recovered, owner));
        }

        flyway().migrate();

        assertThat(query("SELECT user_id || ':' || seen_seq FROM access_notice_reads"))
                .containsExactlyInAnyOrder(owner + ":7", recovered + ":7");
        var events = new JdbcAccessEvents(new DriverManagerDataSource(url));
        var later = events.record(new AccessEvent(
                UUID.randomUUID(),
                0,
                AccessEventKind.RECOVERED_WITH_CODE,
                new UserId(recovered),
                new UserId(recovered),
                // An earlier time does not hide it: notices follow the sequence.
                Instant.parse("2026-12-01T10:00:00Z")));
        assertThat(later.seq()).isEqualTo(8);
        assertThat(events.after(events.seenUpTo(new UserId(owner)).orElseThrow()))
                .containsExactly(later);
    }

    @Test
    void ownersOfAnInstallationWithoutEventsStartAtZero() throws SQLException {
        flyway("12").migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO user_accounts (id, display_name, pin_hash, active, version)"
                    + " VALUES ('a1', 'Anna', 'x', 1, 1)");
            statement.executeUpdate("INSERT INTO user_account_roles (user_id, role) VALUES ('a1', 'OWNER')");
        }

        flyway().migrate();

        assertThat(query("SELECT user_id || ':' || seen_seq FROM access_notice_reads"))
                .containsExactly("a1:0");
    }

    @Test
    void migratesV13WithoutChangingExistingPinsEventsOrNoticePositions() throws SQLException {
        var owner = UserId.newId();
        var other = UserId.newId();
        var at = Instant.parse("2026-12-05T10:00:00Z");
        var issued = new AccessEvent(UUID.randomUUID(), 3, AccessEventKind.RECOVERY_CODE_ISSUED, owner, owner, at);
        var reset = new AccessEvent(UUID.randomUUID(), 7, AccessEventKind.OWNER_PIN_RESET, owner, other, at);
        flyway("13").migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO user_accounts (id, display_name, pin_hash, active, version)
                    VALUES ('%s', 'Anna', '{bcrypt}x', 1, 5), ('%s', 'Oleg', '{bcrypt}y', 1, 2)
                    """.formatted(owner.value(), other.value()));
            statement.executeUpdate("""
                    INSERT INTO user_account_roles (user_id, role) VALUES ('%s', 'OWNER'), ('%s', 'OWNER')
                    """.formatted(owner.value(), other.value()));
            statement.executeUpdate("""
                    INSERT INTO access_notice_reads (user_id, seen_seq) VALUES ('%s', 3), ('%s', 7)
                    """.formatted(owner.value(), other.value()));
            for (AccessEvent event : List.of(issued, reset)) {
                statement.executeUpdate("""
                        INSERT INTO access_events (id, seq, kind, subject_id, actor_id, at)
                        VALUES ('%s', %d, '%s', '%s', '%s', '2026-12-05T10:00:00.000000000Z')
                        """.formatted(
                                event.id(),
                                event.seq(),
                                event.kind(),
                                event.subject().value(),
                                event.actor().value()));
            }
        }

        flyway().migrate();

        var dataSource = new DriverManagerDataSource(url);
        assertThat(new JdbcAccessSettings(dataSource).load()).isEqualTo(AccessSettings.defaults());
        assertThat(query("SELECT id FROM access_settings")).isEmpty();
        assertThat(query(
                        "SELECT pin_hash || ':' || pin_set || ':' || version FROM user_accounts ORDER BY display_name"))
                .containsExactly("{bcrypt}x:1:5", "{bcrypt}y:1:2");
        var events = new JdbcAccessEvents(dataSource);
        assertThat(events.after(0)).containsExactly(issued, reset);
        assertThat(events.seenUpTo(owner)).contains(3L);
        assertThat(events.seenUpTo(other)).contains(7L);

        var modeChange = new AccessEvent(
                UUID.randomUUID(),
                0,
                AccessEventKind.SIGN_IN_MODE_CHANGED,
                owner,
                owner,
                at,
                Optional.of(new AccessEvent.ModeChange(SignInMode.PIN, SignInMode.NAME_PICK)),
                Optional.empty());
        assertThat(events.record(modeChange).seq()).isEqualTo(8);
        assertThat(events.after(7)).containsExactly(modeChange.withSeq(8));

        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO access_settings VALUES (2, 'PIN', 1)"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO access_settings VALUES (1, 'OTHER', 1)"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE user_accounts SET pin_set = 2"))
                    .isInstanceOf(SQLException.class);
        }
        assertThat(query("PRAGMA foreign_key_check")).isEmpty();
    }

    @Test
    void vehiclesNeedAStoredOwnerAndKnownReferences() throws SQLException {
        flyway().migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(
                    "INSERT INTO customers (id, surname, name, patronymic, created_at, created_by, version)"
                            + " VALUES ('c1', 'Petrova', 'Anna', 'Sergeevna', '2026-12-05T10:00:00.000000000Z', 'SYSTEM', 0)");
            int bike = Integer.parseInt(
                    query("SELECT id FROM vehicle_types WHERE name = 'BIKE'").getFirst());
            statement.executeUpdate(vehicle("v1", "c1", "Anna's bike", bike));

            assertThatThrownBy(() -> statement.executeUpdate(vehicle("v2", "nobody", "Lost bike", bike)))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate(vehicle("v3", "c1", "Odd scooter", 99)))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO service_types (name, price, created_at,"
                            + " created_by) VALUES ('Brakes', -1, '2026-12-05T10:00:00.000000000Z', 'SYSTEM')"))
                    .isInstanceOf(SQLException.class);
        }

        assertThat(query("SELECT id FROM vehicles")).containsExactly("v1");
    }

    @Test
    void ownedVehiclesKeepWhatTheOldCatalogueFieldsHeldAndMayShareAName() throws SQLException {
        flyway("25").migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO customers (id, surname, name, created_at, created_by, version)"
                    + " VALUES ('c1', 'Petrova', 'Anna', '2026-12-05T10:00:00.000000000Z', 'SYSTEM', 0)");
            statement.executeUpdate("INSERT INTO countries (id, name, created_at, created_by)"
                    + " VALUES (1, 'Germany', '2026-12-05T10:00:00.000000000Z', 'SYSTEM')");
            statement.executeUpdate(vehicle("v1", "c1", "Blue Merida", null));
            statement.executeUpdate("INSERT INTO vehicles (id, owner_id, name, description, model, issue_year, type_id,"
                    + " country_id, sku, url, created_at, created_by, updated_at, updated_by, version)"
                    + " SELECT 'v2', 'c1', 'City bike', 'Scratched', 'Urban', 2022, id, 1, ' WTU 1 ', 'example.com',"
                    + " '2026-12-05T10:00:00.000000000Z', 'a1', '2026-12-06T10:00:00.000000000Z', 'a2', 4"
                    + " FROM vehicle_types WHERE name = 'BIKE'");
        }

        flyway().migrate();

        assertThat(query("SELECT v.id || '|' || v.name || '|' || v.description || '|' || v.model || '|' || v.issue_year"
                        + " || '|' || t.name || '|' || v.serial_number || '|' || v.created_by || '|' || v.updated_by"
                        + " || '|' || v.version FROM vehicles v JOIN vehicle_types t ON t.id = v.type_id"))
                .containsExactly("v2|City bike|Scratched; Germany; example.com|Urban|2022|BIKE|WTU 1|a1|a2|4");
        assertThat(query("SELECT id FROM vehicles WHERE description IS NULL AND serial_number IS NULL"))
                .containsExactly("v1");
        assertThat(query("SELECT * FROM pragma_foreign_key_check")).isEmpty();
        assertThat(query("SELECT name FROM pragma_table_list WHERE name LIKE 'vehicles%'"))
                .containsExactly("vehicles");
        assertThat(query("SELECT name FROM pragma_index_list('vehicles') WHERE origin = 'c' ORDER BY name"))
                .containsExactly("vehicles_brand_idx", "vehicles_owner_idx", "vehicles_type_idx");
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(vehicle("v3", "c1", "Blue Merida", null));
        }
        assertThat(query("SELECT id FROM vehicles WHERE name = 'Blue Merida' ORDER BY id"))
                .containsExactly("v1", "v3");
    }

    @Test
    void seedsTheVehicleTypesByUniqueCodesThatHaveDisplayNames() throws SQLException {
        flyway().migrate();

        List<String> codes = query("SELECT name FROM vehicle_types ORDER BY id");

        assertThat(codes).containsExactly("BIKE", "KICK_SCOOTER", "E_SCOOTER");
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO vehicle_types (name, created_at, created_by)"
                            + " VALUES ('BIKE', '2026-12-06T10:00:00.000000000Z', 'SYSTEM')"))
                    .isInstanceOf(SQLException.class);
        }
        // The screens show a type by its key in the bundle of tw-core, in every language it ships.
        for (String bundle : List.of("i18n/core/messages.properties", "i18n/core/messages_ru.properties")) {
            Properties names = bundle(bundle);
            assertThat(codes)
                    .allSatisfy(code -> assertThat(names.getProperty("vehicle.type." + code))
                            .as("%s in %s", code, bundle)
                            .isNotBlank());
        }
    }

    @Test
    void aVehicleTypeStoredBeforeTheSeedKeepsItsRow() throws SQLException {
        flyway("7").migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO vehicle_types (id, name, created_at, created_by)"
                    + " VALUES (7, 'BIKE', '2026-12-05T10:00:00.000000000Z', 'SYSTEM')");
        }

        flyway().migrate();

        assertThat(query("SELECT id || ':' || name FROM vehicle_types ORDER BY name"))
                .containsExactly("7:BIKE", "9:E_SCOOTER", "8:KICK_SCOOTER");
    }

    @Test
    void orderNumbersCountUpPerYearInOneStatement() throws SQLException {
        flyway().migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            for (int year : new int[] {2026, 2026, 2027}) {
                statement.executeUpdate("INSERT INTO order_number_sequences (order_year, last_sequence)"
                        + " VALUES (" + year + ", 1)"
                        + " ON CONFLICT (order_year) DO UPDATE SET last_sequence = last_sequence + 1");
            }
        }

        assertThat(query("SELECT order_year || ':' || last_sequence FROM order_number_sequences ORDER BY order_year"))
                .containsExactly("2026:2", "2027:1");
    }

    @Test
    void ordersStoredBeforeDueDatesAreDueOnTheirIntakeDay() throws SQLException {
        flyway("5").migrate();
        storeAcceptedOrder();

        flyway().migrate();

        assertThat(query("SELECT due_date FROM repair_orders")).containsExactly("2026-12-05");
    }

    @Test
    void ordersStoredBeforeActivityLoggingStartWithAnEmptyLog() throws SQLException {
        flyway("9").migrate();
        storeAcceptedOrder();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("UPDATE repair_orders SET due_date = '2026-12-12' WHERE id = 'o1'");
        }

        flyway().migrate();

        assertThat(query("SELECT due_date FROM repair_orders")).containsExactly("2026-12-12");
        assertThat(query("SELECT to_status FROM order_status_changes")).containsExactly("ACCEPTED");
        assertThat(query("SELECT order_id FROM order_activities")).isEmpty();
    }

    @Test
    void dueDateMovesSurviveTheLogThatAlsoKeepsDiagnoses() throws SQLException {
        flyway("18").migrate();
        storeAcceptedOrder();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO order_activities (order_id, position, kind, old_value, new_value,"
                    + " changed_by, changed_at) SELECT 'o1', 0, 'DUE_DATE_MOVED', '2026-12-05', '2026-12-08', id,"
                    + " '2026-12-05T10:00:00.000000000Z' FROM user_accounts LIMIT 1");
        }

        flyway().migrate();

        assertThat(query("SELECT position || ' ' || kind || ' ' || old_value || ' ' || new_value || ' ' || changed_at"
                        + " FROM order_activities WHERE old_fee IS NULL"))
                .containsExactly("0 DUE_DATE_MOVED 2026-12-05 2026-12-08 2026-12-05T10:00:00.000000000Z");
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            assertThatThrownBy(() -> statement.executeUpdate(
                            "INSERT INTO order_activities (order_id, position, kind, old_value, changed_by, changed_at)"
                                    + " SELECT 'o1', 1, 'DIAGNOSIS_REPLACED', 'Worn pads', id, 'x' FROM user_accounts"))
                    .as("a diagnosis without its fee and author")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void theActivityLogSurvivesKeepingWhenTheCustomerWasTold() throws SQLException {
        flyway("21").migrate();
        storeAcceptedOrder();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(
                    "INSERT INTO order_activities (order_id, position, kind, old_value, old_fee, old_by,"
                            + " old_at, changed_by, changed_at) SELECT 'o1', 0, 'DIAGNOSIS_REPLACED', 'Worn pads', 500, id,"
                            + " '2026-12-05T10:00:00.000000000Z', id, '2026-12-05T11:00:00.000000000Z'"
                            + " FROM user_accounts LIMIT 1");
        }

        flyway().migrate();

        assertThat(query("SELECT kind || ' ' || old_value || ' ' || old_fee || ' ' || old_at || ' ' || changed_at"
                        + " FROM order_activities WHERE old_by = changed_by"))
                .containsExactly("DIAGNOSIS_REPLACED Worn pads 500 2026-12-05T10:00:00.000000000Z"
                        + " 2026-12-05T11:00:00.000000000Z");
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            String told = "INSERT INTO order_activities (order_id, position, kind, new_value, changed_by, changed_at)"
                    + " SELECT 'o1', 1, 'CUSTOMER_TOLD', %s, id, 'x' FROM user_accounts LIMIT 1";
            for (String wrong : List.of("NULL", "'LETTER'")) {
                assertThatThrownBy(() -> statement.executeUpdate(told.formatted(wrong)))
                        .as(wrong)
                        .isInstanceOf(SQLException.class);
            }
            statement.executeUpdate(told.formatted("'PHONE'"));
        }
    }

    @Test
    void ordersStoredBeforePaymentsStartWithoutAnyAndEntriesAreChecked() throws SQLException {
        flyway("14").migrate();
        storeAcceptedOrder();

        flyway().migrate();

        assertThat(query("SELECT order_id FROM order_payments")).isEmpty();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(payment(0, "'PAYMENT', 500, 'CARD', '0042', NULL"));
            statement.executeUpdate(payment(1, "'CORRECTION', 500, 'CASH', NULL, 'Typed twice'"));
            for (String wrong : List.of(
                    "'PAYMENT', 0, 'CASH', NULL, NULL",
                    "'PAYMENT', -5, 'CASH', NULL, NULL",
                    "'PAYMENT', 500, 'CHEQUE', NULL, NULL",
                    "'GIFT', 500, 'CASH', NULL, NULL",
                    "'CORRECTION', 500, 'CASH', NULL, NULL")) {
                assertThatThrownBy(() -> statement.executeUpdate(payment(2, wrong)))
                        .as(wrong)
                        .isInstanceOf(SQLException.class);
            }
        }
        assertThat(query("SELECT position FROM order_payments ORDER BY position"))
                .containsExactly("0", "1");
    }

    private static String payment(int position, String values) {
        return "INSERT INTO order_payments (order_id, position, kind, amount, method, receipt_number, note,"
                + " recorded_by, recorded_at) VALUES ('o1', " + position + ", " + values
                + ", 'u1', '2026-12-05T23:30:00.000000000Z')";
    }

    private void storeAcceptedOrder() throws SQLException {
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(
                    "INSERT INTO customers (id, surname, name, patronymic, created_at, created_by, version)"
                            + " VALUES ('c1', 'Petrova', 'Anna', 'Sergeevna', '2026-12-05T10:00:00.000000000Z', 'SYSTEM', 0)");
            statement.executeUpdate("INSERT INTO user_accounts (id, display_name, pin_hash, active, version)"
                    + " VALUES ('u1', 'Oleg', 'x', 1, 1)");
            statement.executeUpdate("INSERT INTO repair_orders (id, number_year, number_sequence, customer_id,"
                    + " subject_id, complaint, status, version) VALUES ('o1', 2026, 1, 'c1', 's1', '', 'ACCEPTED', 1)");
            statement.executeUpdate("INSERT INTO order_status_changes (order_id, position, to_status, changed_by,"
                    + " changed_at) VALUES ('o1', 0, 'ACCEPTED', 'u1', '2026-12-05T23:30:00.000000000Z')");
        }
    }

    @Test
    void optionalPatronymicKeepsTheCustomersAndTheirForeignKeys() throws SQLException {
        flyway("5").migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(
                    "INSERT INTO customers (id, surname, name, patronymic, phone, created_at, created_by, version)"
                            + " VALUES ('c1', 'Petrova', 'Anna', 'Sergeevna', '+375291234567',"
                            + " '2026-12-05T10:00:00.000000000Z', 'SYSTEM', 3)");
            statement.executeUpdate(vehicle("v1", "c1", "Anna's bike", null));
            statement.executeUpdate("INSERT INTO user_accounts (id, display_name, pin_hash, active, version)"
                    + " VALUES ('a1', 'Oleg', '{bcrypt}x', 1, 1)");
            statement.executeUpdate("INSERT INTO repair_orders (id, number_year, number_sequence, customer_id,"
                    + " subject_id, complaint, status, version) VALUES ('o1', 2026, 1, 'c1', 'v1', 'Flat tyre',"
                    + " 'ACCEPTED', 1)");
        }

        flyway().migrate();

        assertThat(query("SELECT surname || ' ' || patronymic || ' ' || phone || ' ' || version FROM customers"))
                .containsExactly("Petrova Sergeevna +375291234567 3");
        assertThat(query("SELECT owner_id FROM vehicles")).containsExactly("c1");
        assertThat(query("SELECT customer_id FROM repair_orders")).containsExactly("c1");
        assertThat(query("SELECT * FROM pragma_foreign_key_check")).isEmpty();
        assertThat(query("SELECT name FROM pragma_table_list WHERE name LIKE 'customers%'"))
                .containsExactly("customers");
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO customers (id, surname, name, created_at, created_by, version)"
                    + " VALUES ('c2', 'Orlova', 'Maria', '2026-12-05T10:00:00.000000000Z', 'SYSTEM', 0)");
            assertThatThrownBy(() -> statement.executeUpdate(vehicle("v2", "nobody", "Lost bike", null)))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("DELETE FROM customers WHERE id = 'c1'"))
                    .isInstanceOf(SQLException.class);
        }
        assertThat(query("SELECT id FROM customers WHERE patronymic IS NULL")).containsExactly("c2");
    }

    @Test
    void extraWorkApprovalKeepsTheWorkItemsTheirHistoryAndTheirForeignKeys() throws SQLException {
        String order = "0b3c8a52-0000-4000-8000-000000000001";
        String brakes = "0b3c8a52-0000-4000-8000-000000000011";
        String chain = "0b3c8a52-0000-4000-8000-000000000012";
        String oleg = "0b3c8a52-0000-4000-8000-000000000021";
        String irina = "0b3c8a52-0000-4000-8000-000000000022";
        flyway("9").migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(
                    "INSERT INTO customers (id, surname, name, patronymic, created_at, created_by, version) VALUES"
                            + " ('0b3c8a52-0000-4000-8000-000000000031', 'Petrova', 'Anna', NULL,"
                            + " '2026-12-05T10:00:00.000000000Z', 'SYSTEM', 0)");
            statement.executeUpdate("INSERT INTO user_accounts (id, display_name, pin_hash, active, version) VALUES"
                    + " ('%s', 'Oleg', 'x', 1, 1), ('%s', 'Irina', 'x', 1, 1)".formatted(oleg, irina));
            statement.executeUpdate("INSERT INTO service_types (id, name, created_at, created_by) VALUES"
                    + " (1, 'BRAKES', '2026-12-05T10:00:00.000000000Z', 'SYSTEM'),"
                    + " (2, 'CHAIN', '2026-12-05T10:00:00.000000000Z', 'SYSTEM')");
            statement.executeUpdate("INSERT INTO spares (id, name, created_at, created_by)"
                    + " VALUES (1, 'BRAKE PADS', '2026-12-05T10:00:00.000000000Z', 'SYSTEM')");
            statement.executeUpdate(("INSERT INTO repair_orders (id, number_year, number_sequence, customer_id,"
                            + " subject_id, complaint, status, diagnosis_findings, diagnosis_fee, diagnosed_by,"
                            + " diagnosed_at, approval_channel, approved_by, approval_total, approval_recorded_by,"
                            + " approved_at, version, due_date) VALUES ('%1$s', 2026, 1,"
                            + " '0b3c8a52-0000-4000-8000-000000000031', '0b3c8a52-0000-4000-8000-000000000041',"
                            + " 'Squeaky brakes', 'IN_PROGRESS', 'Worn pads', 500, '%3$s', '%4$s', 'PHONE',"
                            + " 'Anna Petrova', 5500, '%2$s', '%6$s', 5, '2026-12-09')")
                    .formatted(order, oleg, irina, at(1), at(2), at(4)));
            statement.executeUpdate(("INSERT INTO order_status_changes (order_id, position, from_status, to_status,"
                            + " changed_by, changed_at, note) VALUES"
                            + " ('%1$s', 0, NULL, 'ACCEPTED', '%2$s', '%4$s', NULL),"
                            + " ('%1$s', 1, 'ACCEPTED', 'DIAGNOSIS', '%3$s', '%5$s', NULL),"
                            + " ('%1$s', 2, 'DIAGNOSIS', 'APPROVAL', '%3$s', '%6$s', NULL),"
                            + " ('%1$s', 3, 'APPROVAL', 'IN_PROGRESS', '%2$s', '%7$s', NULL)")
                    .formatted(order, oleg, irina, at(0), at(1), at(2), at(4)));
            statement.executeUpdate(("INSERT INTO work_items (id, order_id, position, service_type_id, labour) VALUES"
                            + " ('%2$s', '%1$s', 0, 1, 3000), ('%3$s', '%1$s', 1, 2, 2000)")
                    .formatted(order, brakes, chain));
            statement.executeUpdate(("INSERT INTO work_item_parts (work_item_id, position, spare_id, quantity,"
                            + " unit_price) VALUES ('%s', 0, 1, 2, 1250)")
                    .formatted(brakes));
            statement.executeUpdate(("INSERT INTO work_item_status_changes (work_item_id, position, from_status,"
                            + " to_status, changed_by, changed_at, note) VALUES"
                            + " ('%1$s', 0, NULL, 'CREATED', '%4$s', '%5$s', NULL),"
                            + " ('%2$s', 0, NULL, 'CREATED', '%4$s', '%5$s', NULL),"
                            + " ('%2$s', 1, 'CREATED', 'CANCELLED', '%3$s', '%6$s', 'Customer keeps the old chain'),"
                            + " ('%1$s', 1, 'CREATED', 'IN_PROGRESS', '%3$s', '%7$s', 'Started on the brakes')")
                    .formatted(brakes, chain, oleg, irina, at(1), at(3), at(5)));
        }

        flyway().migrate();

        assertThat(query("SELECT * FROM pragma_foreign_key_check")).isEmpty();
        assertThat(query("SELECT name FROM pragma_table_list WHERE name LIKE 'work_item%' ORDER BY name"))
                .containsExactly("work_item_parts", "work_item_status_changes", "work_items");
        assertThat(query("SELECT name FROM pragma_index_list('work_items') WHERE origin = 'c'"))
                .contains("work_items_service_type_idx");
        assertThat(query("SELECT id || ' ' || position || ' ' || service_type_id || ' ' || labour"
                        + " || ' ' || coalesce(approval_channel, '-') FROM work_items ORDER BY position"))
                .containsExactly(brakes + " 0 1 3000 -", chain + " 1 2 2000 -");
        assertThat(query("SELECT work_item_id || ' ' || quantity || ' ' || unit_price FROM work_item_parts"))
                .containsExactly(brakes + " 2 1250");
        // Since V16 the order keeps the names; what was stored before takes the ones of today.
        assertThat(query("SELECT service_name FROM work_items ORDER BY position"))
                .containsExactlyElementsOf(query("SELECT name FROM service_types ORDER BY id"));
        assertThat(query("SELECT spare_name FROM work_item_parts")).containsExactly("BRAKE PADS");
        assertThat(query("SELECT work_item_id || ' ' || position || ' ' || to_status || ' ' || changed_by"
                        + " || ' ' || coalesce(note, '-') FROM work_item_status_changes"
                        + " ORDER BY work_item_id, position"))
                .containsExactly(
                        brakes + " 0 CREATED " + irina + " -",
                        brakes + " 1 IN_PROGRESS " + oleg + " Started on the brakes",
                        chain + " 0 CREATED " + irina + " -",
                        chain + " 1 CANCELLED " + oleg + " Customer keeps the old chain");

        RepairOrder loaded = new JdbcOrderRepository(new DriverManagerDataSource(url))
                .find(new OrderId(UUID.fromString(order)))
                .orElseThrow();
        assertThat(loaded.status()).isEqualTo(OrderStatus.IN_PROGRESS);
        assertThat(loaded.estimateTotal()).isEqualTo(new Money(5500));
        assertThat(loaded.items())
                .extracting(
                        item -> item.id().value().toString(),
                        WorkItem::status,
                        item -> item.history().getLast().note(),
                        item -> item.approval().isPresent())
                .containsExactly(
                        tuple(brakes, WorkItemStatus.IN_PROGRESS, "Started on the brakes", false),
                        tuple(chain, WorkItemStatus.CANCELLED, "Customer keeps the old chain", false));
        assertThat(loaded.items().getFirst().history())
                .extracting(StatusChange::to)
                .containsExactly(WorkItemStatus.CREATED, WorkItemStatus.IN_PROGRESS);

        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(("INSERT INTO work_item_status_changes (work_item_id, position, from_status,"
                            + " to_status, changed_by, changed_at) VALUES ('%s', 2, 'IN_PROGRESS', 'DECLINED', '%s',"
                            + " '%s')")
                    .formatted(brakes, oleg, at(6)));
            assertThatThrownBy(() -> statement.executeUpdate(("INSERT INTO work_item_status_changes (work_item_id,"
                                    + " position, to_status, changed_by, changed_at) VALUES ('%s', 3, 'LOST', '%s',"
                                    + " '%s')")
                            .formatted(brakes, oleg, at(6))))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate(("INSERT INTO work_item_status_changes (work_item_id,"
                                    + " position, to_status, changed_by, changed_at) VALUES ('nothing', 0, 'PROPOSED',"
                                    + " '%s', '%s')")
                            .formatted(oleg, at(6))))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate(
                            "INSERT INTO work_item_parts (work_item_id, position, spare_id, quantity, unit_price)"
                                    + " VALUES ('nothing', 0, 1, 1, 100)"))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("DELETE FROM work_items WHERE id = '%s'".formatted(chain)))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void workshopSettingsAreOneRowWithANameAndAKnownPaperFormat() throws SQLException {
        flyway().migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate(workshop(1, "'Spica'", "'ROLL_80'"));

            assertThatThrownBy(() -> statement.executeUpdate(workshop(2, "'Second'", "'A4'")))
                    .isInstanceOf(SQLException.class);
            statement.executeUpdate("DELETE FROM workshop_settings");
            assertThatThrownBy(() -> statement.executeUpdate(workshop(1, "'Spica'", "'A5'")))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate(workshop(1, "'  '", "'A4'")))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate(workshop(1, "NULL", "'A4'")))
                    .isInstanceOf(SQLException.class);
            statement.executeUpdate(workshop(1, "'Spica'", "'A4'"));
            assertThatThrownBy(() -> statement.executeUpdate("UPDATE workshop_settings SET currency = 'Br'"))
                    .isInstanceOf(SQLException.class);
            statement.executeUpdate("UPDATE workshop_settings SET currency = 'BYN'");
        }

        assertThat(query("SELECT id || ' ' || name || ' ' || paper_format FROM workshop_settings"))
                .containsExactly("1 Spica A4");
    }

    @Test
    void keepsTheDataOfAnExistingFile() throws SQLException {
        flyway().migrate();
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO app_meta (key, value) VALUES ('workshop', 'kept')");
        }

        var result = flyway().migrate();

        assertThat(result.migrationsExecuted).isZero();
        assertThat(query("SELECT value FROM app_meta")).containsExactly("kept");
    }

    private static String vehicle(String id, String owner, String name, Integer type) {
        return "INSERT INTO vehicles (id, owner_id, name, type_id, created_at, created_by, version)"
                + " VALUES ('%s', '%s', '%s', %s, '2026-12-05T10:00:00.000000000Z', 'SYSTEM', 0)"
                        .formatted(id, owner, name.replace("'", "''"), type);
    }

    /** A stored time, {@code minutes} after the intake of the order. */
    private static String at(int minutes) {
        return "2026-12-05T10:%02d:00.000000000Z".formatted(minutes);
    }

    private static Properties bundle(String resource) {
        try (InputStream stream = MigrationTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertThat(stream).as(resource).isNotNull();
            Properties properties = new Properties();
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return properties;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String workshop(int id, String name, String paperFormat) {
        return "INSERT INTO workshop_settings (id, name, paper_format, version) VALUES (%d, %s, %s, 1)"
                .formatted(id, name, paperFormat);
    }

    private Flyway flyway() {
        return Flyway.configure().dataSource(url, null, null).load();
    }

    /** Stops after the given version, to store rows in an older schema. */
    private Flyway flyway(String target) {
        return Flyway.configure().dataSource(url, null, null).target(target).load();
    }

    private List<String> query(String sql) throws SQLException {
        try (var connection = DriverManager.getConnection(url);
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            var values = new ArrayList<String>();
            while (rows.next()) {
                values.add(rows.getString(1));
            }
            return values;
        }
    }
}

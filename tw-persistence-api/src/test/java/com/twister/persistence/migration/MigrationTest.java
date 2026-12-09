package com.twister.persistence.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The production migrations on a real SQLite file, see tw-docs/adr/0009. */
class MigrationTest {

    @TempDir
    Path temporaryFolder;

    private String url;

    @BeforeEach
    void createDataFolder() throws IOException {
        // Like a Windows profile folder: a space and a letter outside ASCII.
        var dataFolder = Files.createDirectory(temporaryFolder.resolve("René Workshop"));
        // The settings of the desktop app: some statements, like a change of journal_mode, fail with them in place.
        url = "jdbc:sqlite:" + dataFolder.resolve("twister.db") + "?foreign_keys=on&journal_mode=WAL&busy_timeout=5000";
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
            assertThatThrownBy(() -> statement.executeUpdate(vehicle("v4", "c1", "Anna's bike", bike)))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> statement.executeUpdate("INSERT INTO service_types (name, price, created_at,"
                            + " created_by) VALUES ('Brakes', -1, '2026-12-05T10:00:00.000000000Z', 'SYSTEM')"))
                    .isInstanceOf(SQLException.class);
        }

        assertThat(query("SELECT id FROM vehicles")).containsExactly("v1");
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

package com.twister.persistence.sample;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleId;
import com.twister.payload.SpareFilter;
import com.twister.persistence.SqliteTestDatabase;
import com.twister.workflow.access.BCryptPinHasher;
import com.twister.workflow.access.UserAccounts;
import com.twister.workflow.customer.CustomerVisits;
import com.twister.workflow.customer.Visits;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.order.Board;
import com.twister.workflow.order.BoardFilter;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.vehicle.VehicleDao;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Year;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The sample data in {@code sample-data/} (TW-106) loads into a fresh database that only the production migrations
 * have touched, as its README tells the owner, and reads back through the real adapters. A schema change the script
 * does not follow fails here instead of on the owner's machine.
 *
 * <p>Its own file, not the shared one of {@code SqliteJpaTest}: other tests empty that one, seeded vehicle types
 * included. Without a test transaction, so every read goes to the file.
 */
@DataJpaTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(initializers = SampleDataTest.FreshDatabase.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SampleDataTest {

    private static final String SCRIPT = "sample-data/sample-data.sql";

    private final CustomerDao customers;
    private final CustomerVisits visits;
    private final VehicleDao vehicles;
    private final OrderRepository orders;
    private final OrderQueries queries;
    private final UserAccounts staff;
    private final ReferenceDao<ServiceType> serviceTypes;
    private final SpareDao spares;

    private LocalDate today;

    private List<BoardRow> board;

    @Autowired
    SampleDataTest(
            CustomerDao customers,
            CustomerVisits visits,
            VehicleDao vehicles,
            OrderRepository orders,
            OrderQueries queries,
            UserAccounts staff,
            ReferenceDao<ServiceType> serviceTypes,
            SpareDao spares) {
        this.customers = customers;
        this.visits = visits;
        this.vehicles = vehicles;
        this.orders = orders;
        this.queries = queries;
        this.staff = staff;
        this.serviceTypes = serviceTypes;
        this.spares = spares;
    }

    /** Runs the script as the sqlite3 CLI would, on its own connection; dot-commands are for the CLI only. */
    @BeforeAll
    void loadTheScript() throws SQLException {
        String sql = script().lines().filter(line -> !line.startsWith(".")).collect(Collectors.joining("\n"));
        try (var connection = DriverManager.getConnection(FreshDatabase.url());
                var statement = connection.createStatement()) {
            // The driver hands the whole text to sqlite3_exec, which runs every statement in turn.
            statement.executeUpdate(sql);
        }
        today = LocalDate.now();
        Board all = queries.board(BoardFilter.all(today, 1_000));
        board = all.rows();
        assertThat(all.total()).isEqualTo(200);
    }

    @Test
    void customersFillMoreThanTwoPagesOfFifty() {
        List<Customer> pages = Stream.of(0, 50, 100)
                .flatMap(offset -> customers.findRecentFirst(offset, 50).stream())
                .toList();

        assertThat(customers.count()).isEqualTo(120);
        assertThat(customers.findRecentFirst(100, 50)).hasSize(20);
        assertThat(pages.stream().map(Customer::id).distinct()).hasSize(120);
        assertThat(pages).extracting(Customer::surname).contains("O'Brien", "Müller", "Øster", "Martínez");
        assertThat(pages).extracting(Customer::name).contains("Zoë", "José");
    }

    @Test
    void someCustomersComeOftenManyOnceAndSomeNever() {
        List<CustomerId> everyone =
                customers.findRecentFirst(0, 200).stream().map(Customer::id).toList();
        Map<CustomerId, Visits> byCustomer = visits.forCustomers(everyone);

        assertThat(everyone.size() - byCustomer.size()).isGreaterThanOrEqualTo(10);
        assertThat(byCustomer.values().stream().filter(visit -> visit.orders() == 1))
                .hasSizeGreaterThanOrEqualTo(50);
        assertThat(byCustomer.values().stream().mapToInt(Visits::orders).max().orElse(0))
                .isGreaterThanOrEqualTo(8);
    }

    @Test
    void ordersAreInEveryStatus() {
        assertThat(board.stream().map(BoardRow::status).collect(Collectors.toSet()))
                .containsExactlyInAnyOrderElementsOf(EnumSet.allOf(OrderStatus.class));
    }

    @Test
    void everyOrderRestoresAsAnAggregateAndOpensAsACard() {
        for (BoardRow row : board) {
            RepairOrder order = orders.find(row.id()).orElseThrow();
            OrderCard card = queries.details(row.id(), today).orElseThrow();

            assertThat(order.status()).as(row.number().toString()).isEqualTo(row.status());
            assertThat(card.history().getLast().to()).isEqualTo(row.status());
            assertThat(card.history())
                    .allSatisfy(entry -> assertThat(entry.byName()).isNotNull());
            assertThat(card.items()).allSatisfy(item -> {
                assertThat(item.serviceTypeName()).isNotNull();
                assertThat(item.parts())
                        .allSatisfy(part -> assertThat(part.spareName()).isNotNull());
            });
        }
    }

    @Test
    void handedOverOrdersHaveTheirWholeHistory() {
        List<BoardRow> handedOver = board.stream()
                .filter(row -> row.status() == OrderStatus.HANDED_OVER)
                .toList();

        assertThat(handedOver).hasSizeGreaterThanOrEqualTo(100);
        for (BoardRow row : handedOver) {
            RepairOrder order = orders.find(row.id()).orElseThrow();
            assertThat(order.history())
                    .extracting(change -> change.to())
                    .startsWith(OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS)
                    .endsWith(OrderStatus.READY, OrderStatus.HANDED_OVER);
            assertThat(order.diagnosis()).isPresent();
        }
    }

    @Test
    void boardShowsOverdueOrdersFirstAndDueDatesAroundToday() {
        Set<OrderStatus> open = EnumSet.of(
                OrderStatus.ACCEPTED,
                OrderStatus.DIAGNOSIS,
                OrderStatus.APPROVAL,
                OrderStatus.IN_PROGRESS,
                OrderStatus.WAITING_FOR_PARTS);
        List<BoardRow> active =
                board.stream().filter(row -> open.contains(row.status())).toList();
        long overdue = board.stream().filter(BoardRow::overdue).count();

        assertThat(overdue).isPositive();
        assertThat(board.subList(0, (int) overdue)).allMatch(BoardRow::overdue);
        assertThat(active).anyMatch(row -> row.dueDate().equals(today));
        assertThat(active).anyMatch(row -> row.dueDate().isAfter(today));
        assertThat(queries.board(page(0)).rows()).hasSize(100);
        assertThat(queries.board(page(100)).rows()).hasSize(100);
        assertThat(queries.board(new BoardFilter(open, null, null, null, null, today, 1_000, 0))
                        .total())
                .isEqualTo(active.size());
    }

    @Test
    void boardFindsAnOrderByNumberPhoneAndName() {
        BoardRow row = board.get(board.size() / 2);
        String phoneDigits = row.customerPhone().substring(row.customerPhone().length() - 6);

        assertThat(search(null, row.number().year(), row.number().sequence(), null))
                .contains(row.id());
        assertThat(search(null, null, null, phoneDigits)).contains(row.id());
        // An ASCII name in its exact case: case folding outside ASCII is TW-45.
        assertThat(queries.board(new BoardFilter(Set.of(), "O'Brien", null, null, null, today, 100, 0))
                        .rows())
                .isNotEmpty()
                .allMatch(found -> found.customerSurname().equals("O'Brien"));
    }

    @Test
    void someHandedOverOrdersAreStillOwedFor() {
        List<BoardRow> owed = queries.board(
                        new BoardFilter(Set.of(), null, null, null, null, today, 1_000, 0, null, true))
                .rows();

        assertThat(owed)
                .isNotEmpty()
                .hasSizeLessThan(20)
                .allMatch(row -> row.status() == OrderStatus.HANDED_OVER
                        && !row.balance().paid().equals(Money.ZERO));
        assertThat(board).noneMatch(row -> !row.balance().overpaid().equals(Money.ZERO));
    }

    @Test
    void ordersAreOpenedForVehiclesOfTheirCustomers() {
        for (BoardRow row : board) {
            Vehicle vehicle = vehicles.findById(VehicleId.of(row.subjectId())).orElseThrow();

            assertThat(vehicle.owner()).isEqualTo(row.customerId());
            assertThat(vehicle.type().getName()).isIn("BIKE", "KICK_SCOOTER", "E_SCOOTER");
        }
    }

    @Test
    void theNextIntakeContinuesTheNumbersOfThisYear() {
        int year = today.getYear();
        long thisYear =
                board.stream().filter(row -> row.number().year() == year).count();

        assertThat(orders.nextNumber(Year.of(year)).sequence()).isEqualTo(thisYear + 1);
    }

    @Test
    void staffSignInWithThePinsOfTheReadme() {
        var hasher = new BCryptPinHasher();
        Map<String, UserAccount> byName =
                staff.all().stream().collect(Collectors.toMap(UserAccount::displayName, Function.identity()));

        assertThat(byName).containsOnlyKeys("Olivia Bennett", "Sam Carter", "Mike Novak", "Dana Reyes", "Tom Hughes");
        assertThat(byName.get("Olivia Bennett").roles()).containsExactly(Role.OWNER);
        assertThat(byName.get("Dana Reyes").roles()).containsExactlyInAnyOrder(Role.FRONT_DESK, Role.MECHANIC);
        assertThat(byName.get("Tom Hughes").active()).isFalse();
        Map.of("Olivia Bennett", "1111", "Sam Carter", "2222", "Mike Novak", "3333", "Dana Reyes", "4444")
                .forEach((name, pin) -> assertThat(
                                hasher.matches(new Pin(pin), byName.get(name).pinHash()))
                        .as(name)
                        .isTrue());
    }

    @Test
    void priceListAndSparesAreStocked() {
        assertThat(serviceTypes.findAll()).hasSize(42).allMatch(service -> service.getPrice() != null);
        assertThat(spares.find(SpareFilter.builder().build()))
                .hasSize(60)
                .anyMatch(spare -> spare.getWarehouseQuantity() == 0);
    }

    private BoardFilter page(int offset) {
        return new BoardFilter(Set.of(), null, null, null, null, today, 100, offset);
    }

    private List<Object> search(String name, Integer year, Integer sequence, String phone) {
        return queries.board(new BoardFilter(Set.of(), name, year, sequence, phone, today, 1_000, 0)).rows().stream()
                .map(row -> (Object) row.id())
                .toList();
    }

    private static String script() {
        try (InputStream stream = SampleDataTest.class.getClassLoader().getResourceAsStream(SCRIPT)) {
            assertThat(stream).as(SCRIPT).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.US_ASCII);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A new file for this class, with the settings of the desktop app. */
    static class FreshDatabase implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        private static final Path FILE = createFolder().resolve("twister.db");

        static String url() {
            return SqliteTestDatabase.url(FILE);
        }

        @Override
        public void initialize(ConfigurableApplicationContext context) {
            TestPropertyValues.of("spring.datasource.url=" + url()).applyTo(context);
        }

        private static Path createFolder() {
            try {
                Path build = Files.createDirectories(Path.of("build", "sqlite-tests"));
                return Files.createTempDirectory(build, "sample-data-");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}

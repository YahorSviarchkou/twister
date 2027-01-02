package com.twister.persistence.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.reference.Spare;
import com.twister.domain.shared.Money;
import com.twister.domain.stock.StockMovement;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.stock.PartsStock;
import com.twister.workflow.stock.StockMovements;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcStockMovementsTest {

    private static final Instant AT = Instant.parse("2027-01-02T10:00:00.123456789Z");
    private static final LocalDate TODAY = LocalDate.of(2027, 1, 2);
    private static final UserId BY = UserId.newId();

    @Autowired
    private StockMovements movements;

    @Autowired
    private SpareDao spares;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private DataSource dataSource;

    private WorkItemId brakes;
    private WorkItemId chain;
    private long pads;

    @BeforeEach
    void anOrderWithTwoItems() {
        SqliteTables.clear(dataSource);
        var jdbc = new JdbcTemplate(dataSource);
        var customer = CustomerId.newId();
        jdbc.update(
                "INSERT INTO customers (id, surname, name, created_at, created_by, version)"
                        + " VALUES (?, 'Petrova', 'Anna', '2027-01-02T10:00:00.000000000Z', 'SYSTEM', 0)",
                customer.value().toString());
        jdbc.update(
                "INSERT INTO user_accounts (id, display_name, pin_hash, active, version) VALUES (?, 'Oleg', 'x', 1, 1)",
                BY.value().toString());
        jdbc.update("INSERT INTO service_types (id, name, created_at, created_by)"
                + " VALUES (1, 'Brakes', '2027-01-02T10:00:00.000000000Z', 'SYSTEM')");
        pads = spares.save(Spare.builder().name("Pads").warehouseQuantity(5).build())
                .getId();
        RepairOrder order = RepairOrder.accept(
                orders.nextNumber(Year.of(2027)),
                customer,
                new SubjectId(customer.value()),
                "Squeaks",
                IntakeNotes.NONE,
                TODAY,
                TODAY,
                BY,
                AT);
        order.startDiagnosis(BY, AT);
        brakes = order.addWorkItem(1, new Money(100), List.of(), BY, AT).id();
        chain = order.addWorkItem(1, new Money(100), List.of(), BY, AT).id();
        orders.save(order);
    }

    @Test
    void movementsOfAnItemAreReadInTheOrderTheyWereRecorded() {
        var taken = new StockMovement(pads, brakes, -1, 2, BY, AT);
        // The clock went back: the order of recording counts.
        var returned = new StockMovement(pads, brakes, 1, 0, BY, AT.minusSeconds(60));
        movements.record(taken);
        movements.record(new StockMovement(pads, chain, -1, 0, BY, AT));
        movements.record(returned);

        assertThat(movements.of(brakes)).containsExactly(taken, returned);
        assertThat(movements.of(WorkItemId.newId())).isEmpty();
    }

    @Test
    void theStockAndItsRecordAreStoredTogetherOrNotAtAll() {
        var stock = new PartsStock(spares, movements);
        var transaction = new TransactionTemplate(transactions);
        var parts = List.of(new PartLine(pads, 2, Money.ZERO));

        transaction.executeWithoutResult(status -> {
            stock.writeOff(brakes, parts, BY, AT);
            status.setRollbackOnly();
        });
        assertThat(stockOfPads()).isEqualTo(5);
        assertThat(movements.of(brakes)).isEmpty();

        transaction.executeWithoutResult(status -> stock.writeOff(brakes, parts, BY, AT));
        assertThat(stockOfPads()).isEqualTo(3);
        transaction.executeWithoutResult(status -> stock.putBack(brakes, BY, AT));
        assertThat(stockOfPads()).isEqualTo(5);
        assertThat(movements.of(brakes)).extracting(StockMovement::change).containsExactly(-2, 2);
    }

    @Test
    void aMovementOfAnUnknownItemIsRefused() {
        var unknown = new StockMovement(pads, WorkItemId.newId(), -1, 0, BY, AT);

        assertThatThrownBy(() -> movements.record(unknown)).isInstanceOf(DataAccessException.class);
    }

    private int stockOfPads() {
        return spares.findById(pads).orElseThrow().getWarehouseQuantity();
    }
}

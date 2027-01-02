package com.twister.desktop.app;

import static com.twister.domain.order.OrderStatus.ACCEPTED;
import static com.twister.domain.order.OrderStatus.APPROVAL;
import static com.twister.domain.order.OrderStatus.DIAGNOSIS;
import static com.twister.domain.order.OrderStatus.HANDED_OVER;
import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static com.twister.domain.order.OrderStatus.READY;
import static com.twister.domain.order.OrderStatus.WAITING_FOR_PARTS;
import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.DesktopSession;
import com.twister.domain.access.Pin;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.Balance;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.access.SetUpFirstOwner;
import com.twister.workflow.access.SetUpFirstOwnerHandler;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.FindCustomers;
import com.twister.workflow.customer.FindCustomersHandler;
import com.twister.workflow.customer.RegisterCustomer;
import com.twister.workflow.customer.RegisterCustomerHandler;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.AcceptOrderHandler;
import com.twister.workflow.order.AddWorkItem;
import com.twister.workflow.order.AddWorkItemHandler;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.ApproveEstimateHandler;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.ChangeDueDateHandler;
import com.twister.workflow.order.ChangeWorkItemStatus;
import com.twister.workflow.order.ChangeWorkItemStatusHandler;
import com.twister.workflow.order.HandOverOrder;
import com.twister.workflow.order.HandOverOrderHandler;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.order.PaymentEntry;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.RecordDiagnosisHandler;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.StartDiagnosisHandler;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.SubmitEstimateHandler;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.AddServiceTypeHandler;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareHandler;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Year;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * The done-when of #31: one order from intake to handover through the assembled app, on a new SQLite file. Every step
 * is its own transaction, so each one loads the order from the file the previous one wrote.
 */
@SpringBootTest(
        classes = TwisterDesktopApplication.class,
        properties = "twister.data-dir=${user.dir}/" + OrderLifecycleTest.DATA_DIR)
class OrderLifecycleTest {

    static final String DATA_DIR = "build/test-data/order-lifecycle";

    @Autowired
    private ApplicationContext context;

    @BeforeAll
    static void startAsANewInstallation() throws IOException, InterruptedException {
        Path folder = Path.of(DATA_DIR);
        if (Files.exists(folder)) {
            try (Stream<Path> paths = Files.walk(folder)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
        // The session tells the screens about the signed-in person on the FX thread.
        FxPlatform.start();
    }

    @Test
    void bikeGoesFromIntakeToHandOver() throws SQLException {
        // The owner sets up the app and holds every permission.
        bean(DesktopSession.class)
                .signIn(bean(SetUpFirstOwnerHandler.class)
                        .handle(new SetUpFirstOwner("Oleg", new Pin("1234")))
                        .actor());
        long chainService =
                bean(AddServiceTypeHandler.class).handle(new AddServiceType("Chain", null, new Money(3_000)));
        long brakeService =
                bean(AddServiceTypeHandler.class).handle(new AddServiceType("Brakes", null, new Money(2_000)));
        long pads =
                bean(AddSpareHandler.class).handle(new AddSpare("Brake pads", null, null, null, new Money(4_500), 5));
        CustomerId anna = bean(RegisterCustomerHandler.class)
                .handle(new RegisterCustomer("Petrova", "Anna", null, "+375 29 000 00 00", null));
        VehicleId bike = bean(RegisterVehicleHandler.class)
                .handle(new RegisterVehicle(anna, "Anna's bike", null, "Urban-X", 2022, null, null, null, null, null));

        LocalDate today = LocalDate.now(bean(Clock.class));
        OrderId id = bean(AcceptOrderHandler.class)
                .handle(new AcceptOrder(anna, bike.asSubject(), "Brakes squeal", IntakeNotes.NONE, today.plusDays(2)))
                .id();
        bean(StartDiagnosisHandler.class).handle(new StartDiagnosis(id));
        bean(RecordDiagnosisHandler.class)
                .handle(new RecordDiagnosis(id, "Worn brake pads, loose chain", new Money(1_000)));
        WorkItemId chain =
                bean(AddWorkItemHandler.class).handle(new AddWorkItem(id, chainService, new Money(3_000), List.of()));
        WorkItemId brakes = bean(AddWorkItemHandler.class)
                .handle(new AddWorkItem(
                        id, brakeService, new Money(2_000), List.of(new PartLine(pads, 2, new Money(4_500)))));
        bean(SubmitEstimateHandler.class).handle(new SubmitEstimate(id));
        long submitted = bean(OrderRepository.class).get(id).version();
        bean(ApproveEstimateHandler.class)
                .handle(new ApproveEstimate(id, submitted, ApprovalChannel.PHONE, "Anna Petrova"));
        change(id, chain, WorkItemAction.START);
        change(id, chain, WorkItemAction.FINISH);
        change(id, brakes, WorkItemAction.WAIT_FOR_PARTS);
        // The pads take a week, so the front desk moves the promised day.
        LocalDate promised = bean(OrderRepository.class).get(id).dueDate();
        bean(ChangeDueDateHandler.class).handle(new ChangeDueDate(id, promised, today.plusDays(7)));
        change(id, brakes, WorkItemAction.PARTS_ARRIVED);
        change(id, brakes, WorkItemAction.FINISH);
        var payment = new PaymentEntry(PaymentKind.PAYMENT, new Money(10_000), PaymentMethod.CARD, "0042", null);
        bean(HandOverOrderHandler.class)
                .handle(new HandOverOrder(
                        id, bean(OrderRepository.class).get(id).version(), payment, "Pays on Friday"));

        RepairOrder order = bean(OrderRepository.class).get(id);
        assertThat(order.number()).hasToString(Year.now() + "-0001");
        assertThat(order.status()).isEqualTo(HANDED_OVER);
        assertThat(order.dueDate()).isEqualTo(today.plusDays(7));
        assertThat(order.history())
                .extracting(StatusChange::to)
                .containsExactly(
                        ACCEPTED, DIAGNOSIS, APPROVAL, IN_PROGRESS, WAITING_FOR_PARTS, IN_PROGRESS, READY, HANDED_OVER);
        assertThat(order.item(brakes).history())
                .extracting(StatusChange::to)
                .containsExactly(
                        WorkItemStatus.CREATED,
                        WorkItemStatus.WAITING_FOR_PARTS,
                        WorkItemStatus.IN_PROGRESS,
                        WorkItemStatus.DONE);
        assertThat(order.item(brakes).parts()).containsExactly(new PartLine(pads, 2, new Money(4_500)));
        assertThat(order.estimateTotal()).isEqualTo(new Money(14_000));
        assertThat(order.approval().orElseThrow().total()).isEqualTo(new Money(14_000));
        assertThat(order.diagnosis().orElseThrow().fee()).isEqualTo(new Money(1_000));

        assertThat(order.balance()).isEqualTo(new Balance(new Money(15_000), new Money(10_000)));

        assertThat(queryFile("SELECT count(*) FROM work_items")).isEqualTo("2");
        assertThat(queryFile("SELECT amount FROM order_payments")).isEqualTo("10000");
        assertThat(queryFile("SELECT warehouse_quantity FROM spares")).isEqualTo("3");
        assertThat(queryFile("SELECT change FROM stock_movements")).isEqualTo("-2");
        assertThat(queryFile("SELECT status FROM repair_orders")).isEqualTo("HANDED_OVER");
        assertThat(queryFile("SELECT due_date FROM repair_orders"))
                .isEqualTo(today.plusDays(7).toString());

        // The next intake finds her by the phone, with her bike and this visit.
        CustomerMatch found = bean(FindCustomersHandler.class)
                .handle(new FindCustomers("29 000", 5))
                .getFirst();
        assertThat(found.id()).isEqualTo(anna);
        assertThat(found.phone()).isEqualTo("+375290000000");
        assertThat(found.vehicles()).extracting(CustomerMatch.OwnedVehicle::id).containsExactly(bike);
        assertThat(found.orderCount()).isOne();
        assertThat(found.lastVisit()).isEqualTo(order.history().getLast().at());
    }

    private void change(OrderId id, WorkItemId item, WorkItemAction action) {
        RepairOrder order = bean(OrderRepository.class).get(id);
        bean(ChangeWorkItemStatusHandler.class)
                .handle(new ChangeWorkItemStatus(id, item, order.item(item).status(), action, order.version()));
    }

    /** Reads the file itself, past every adapter. */
    private String queryFile(String sql) throws SQLException {
        try (var connection = bean(DataSource.class).getConnection();
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }

    private <T> T bean(Class<T> type) {
        return context.getBean(type);
    }
}

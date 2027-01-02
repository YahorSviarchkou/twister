package com.twister.workflow.order.support;

import com.twister.domain.order.ApprovalPolicy;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.access.AccessTestWorkflow.MovingClock;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.customer.InMemoryCustomerDao;
import com.twister.workflow.dao.reference.InMemoryReferenceDao;
import com.twister.workflow.dao.reference.InMemorySpareDao;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.AcceptOrderHandler;
import com.twister.workflow.order.AddWorkItem;
import com.twister.workflow.order.AddWorkItemHandler;
import com.twister.workflow.order.ApproveEstimateHandler;
import com.twister.workflow.order.ApproveExtraWorkHandler;
import com.twister.workflow.order.CancelOrder;
import com.twister.workflow.order.CancelOrderHandler;
import com.twister.workflow.order.ChangeDueDateHandler;
import com.twister.workflow.order.ChangeWorkItemStatus;
import com.twister.workflow.order.ChangeWorkItemStatusHandler;
import com.twister.workflow.order.CloseWithoutRepairHandler;
import com.twister.workflow.order.DeclineEstimateHandler;
import com.twister.workflow.order.DeclineExtraWorkHandler;
import com.twister.workflow.order.FindOrderHandler;
import com.twister.workflow.order.HandOverOrder;
import com.twister.workflow.order.HandOverOrderHandler;
import com.twister.workflow.order.OfferedWork;
import com.twister.workflow.order.OpenOrderHandler;
import com.twister.workflow.order.OrderChanges;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.order.PaymentEntry;
import com.twister.workflow.order.ProposeExtraWork;
import com.twister.workflow.order.ProposeExtraWorkHandler;
import com.twister.workflow.order.RecordCustomerToldHandler;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.RecordDiagnosisHandler;
import com.twister.workflow.order.RecordPayment;
import com.twister.workflow.order.RecordPaymentHandler;
import com.twister.workflow.order.ReopenWorkItemHandler;
import com.twister.workflow.order.ReturnToDiagnosisHandler;
import com.twister.workflow.order.ShowBoardHandler;
import com.twister.workflow.order.ShowCustomerOrdersHandler;
import com.twister.workflow.order.ShowPersonActivityHandler;
import com.twister.workflow.order.ShowSummaryHandler;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.StartDiagnosisHandler;
import com.twister.workflow.order.SubmitEstimateHandler;
import com.twister.workflow.stock.InMemoryStockMovements;
import com.twister.workflow.stock.PartsStock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * The order use cases wired by hand over in-memory ports: the real workflow, nothing mocked. The clock stands at
 * {@link #NOW} in UTC until the test moves it, for example to make an order overdue.
 */
public class TestWorkflow {

    public static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    /** The workshop's calendar day at {@link #NOW}. */
    public static final LocalDate TODAY = LocalDate.of(2026, 12, 5);
    /** The due date {@link #intake} promises: four days after the intake. */
    public static final LocalDate DUE = TODAY.plusDays(4);

    public final MovingClock clock = new MovingClock();
    public final InMemoryOrderRepository orders = new InMemoryOrderRepository();
    /** Registers customers at the clock's instant. */
    public final InMemoryCustomerDao customers = new InMemoryCustomerDao(clock);

    public final KnownSubjects subjects = new KnownSubjects();
    public final RecordingEventPublisher events = new RecordingEventPublisher();
    public final SwitchableActor session = new SwitchableActor();
    public final AccessPolicy access = new RolePermissions();
    /** Knows the staff of {@link SwitchableActor} by name; services and spares are named by the test. */
    public final InMemoryOrderQueries queries = new InMemoryOrderQueries(orders, customers);

    private ApprovalPolicy approvalPolicy = ApprovalPolicy.ALWAYS_ASK;

    public final AcceptOrderHandler accept;
    public final StartDiagnosisHandler startDiagnosis;
    public final RecordDiagnosisHandler recordDiagnosis;
    public final AddWorkItemHandler addWorkItem;
    public final SubmitEstimateHandler submitEstimate;
    public final ApproveEstimateHandler approveEstimate;
    public final ProposeExtraWorkHandler proposeExtraWork;
    public final ApproveExtraWorkHandler approveExtraWork;
    public final DeclineExtraWorkHandler declineExtraWork;
    public final CloseWithoutRepairHandler closeWithoutRepair;
    public final DeclineEstimateHandler declineEstimate;
    public final ReturnToDiagnosisHandler returnToDiagnosis;
    public final CancelOrderHandler cancel;
    public final ChangeWorkItemStatusHandler changeWorkItem;
    public final ReopenWorkItemHandler reopenWorkItem;
    public final HandOverOrderHandler handOver;
    public final RecordPaymentHandler recordPayment;
    public final ChangeDueDateHandler changeDueDate;
    public final RecordCustomerToldHandler recordCustomerTold;
    /** Empty unless a test fills them: work on an order names services and spares only by id. */
    public final InMemoryReferenceDao<ServiceType> serviceTypes = new InMemoryReferenceDao<>();

    public final InMemorySpareDao spares = new InMemorySpareDao();
    public final InMemoryStockMovements stockMovements = new InMemoryStockMovements();
    public final ShowBoardHandler showBoard;
    public final FindOrderHandler find;
    public final ShowSummaryHandler showSummary;
    public final OpenOrderHandler openOrder;
    public final ShowCustomerOrdersHandler customerOrders;
    public final ShowPersonActivityHandler personActivity;

    public TestWorkflow() {
        this(null);
    }

    /** With another repository, for example one that fails on save. */
    public TestWorkflow(OrderRepository repository) {
        OrderRepository store = repository == null ? orders : repository;
        var changes = new OrderChanges(store, events, session, clock, access);
        accept = new AcceptOrderHandler(store, customers, subjects, events, session, clock, access);
        var stock = new PartsStock(spares, stockMovements);
        startDiagnosis = new StartDiagnosisHandler(changes);
        recordDiagnosis = new RecordDiagnosisHandler(changes);
        var offered = new OfferedWork(serviceTypes, spares);
        addWorkItem = new AddWorkItemHandler(changes, offered);
        submitEstimate = new SubmitEstimateHandler(changes, () -> approvalPolicy);
        approveEstimate = new ApproveEstimateHandler(changes);
        proposeExtraWork = new ProposeExtraWorkHandler(changes, () -> approvalPolicy, offered);
        approveExtraWork = new ApproveExtraWorkHandler(changes);
        declineExtraWork = new DeclineExtraWorkHandler(changes);
        closeWithoutRepair = new CloseWithoutRepairHandler(changes);
        declineEstimate = new DeclineEstimateHandler(changes);
        returnToDiagnosis = new ReturnToDiagnosisHandler(changes);
        cancel = new CancelOrderHandler(changes);
        changeWorkItem = new ChangeWorkItemStatusHandler(changes, stock);
        reopenWorkItem = new ReopenWorkItemHandler(changes, stock);
        handOver = new HandOverOrderHandler(changes);
        recordPayment = new RecordPaymentHandler(changes);
        changeDueDate = new ChangeDueDateHandler(changes, clock);
        recordCustomerTold = new RecordCustomerToldHandler(changes);
        showBoard = new ShowBoardHandler(queries, subjects, session, access, clock);
        find = new FindOrderHandler(queries, session, access, clock);
        showSummary = new ShowSummaryHandler(queries, subjects, session, access, clock);
        openOrder = new OpenOrderHandler(queries, store, subjects, session, access, clock);
        personActivity = new ShowPersonActivityHandler(queries, session, access);
        customerOrders = new ShowCustomerOrdersHandler(queries, subjects, session, access, clock);
        for (var actor : List.of(SwitchableActor.OWNER, SwitchableActor.FRONT_DESK, SwitchableActor.MECHANIC)) {
            queries.nameUser(actor.userId(), actor.displayName());
        }
    }

    /** Estimates and extra work items strictly below this amount are approved without a call. */
    public void approveWithoutCallBelow(long minor) {
        approvalPolicy = new ApprovalPolicy(new Money(minor));
    }

    /** The order as stored now. */
    public RepairOrder stored(OrderId id) {
        return orders.get(id);
    }

    /** Intake of a registered customer's registered vehicle, due on {@link #DUE}. */
    public AcceptOrder intake(String complaint) {
        return new AcceptOrder(customers.register("Ivanova"), subjects.register(), complaint, IntakeNotes.NONE, DUE);
    }

    /** A new order at intake. */
    public OrderId newOrder() {
        return accept.handle(intake("Makes a noise")).id();
    }

    /** A new order in diagnosis with its report recorded and no work items yet. */
    public OrderId diagnosedOrder() {
        OrderId id = newOrder();
        startDiagnosis.handle(new StartDiagnosis(id));
        recordDiagnosis.handle(new RecordDiagnosis(id, 0, "Worn chain", new Money(500)));
        return id;
    }

    /** Adds a job without parts. */
    public WorkItemId addItem(OrderId id, long labour) {
        return addWorkItem.handle(new AddWorkItem(id, 1, new Money(labour), List.of()));
    }

    public WorkItemId proposeExtraWork(OrderId id, long labour) {
        return proposeExtraWork.handle(new ProposeExtraWork(id, 1, new Money(labour), List.of()));
    }

    /** Moves the item as the user would, from its stored status and the order's stored version. */
    public void move(OrderId id, WorkItemId item, WorkItemAction action) {
        RepairOrder order = stored(id);
        changeWorkItem.handle(
                new ChangeWorkItemStatus(id, item, order.item(item).status(), action, order.version()));
    }

    /** Hands the vehicle over without a payment; a debt goes with a reason. */
    public void handOver(OrderId id) {
        handOver.handle(new HandOverOrder(id, stored(id).version(), null, "Pays on Friday"));
    }

    /** Records a cash payment. */
    public void pay(OrderId id, long minor) {
        recordPayment.handle(new RecordPayment(
                id,
                stored(id).version(),
                new PaymentEntry(PaymentKind.PAYMENT, new Money(minor), PaymentMethod.CASH, null, null)));
    }

    /** Cancels the order as the user would, from its stored version. */
    public void cancel(OrderId id, String reason) {
        cancel.handle(new CancelOrder(id, stored(id).version(), reason));
    }
}

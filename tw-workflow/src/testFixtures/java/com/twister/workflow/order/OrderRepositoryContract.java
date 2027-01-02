package com.twister.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.Approval;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.ApprovalPolicy;
import com.twister.domain.order.DiagnosisReplaced;
import com.twister.domain.order.DiagnosticReport;
import com.twister.domain.order.DueDateMoved;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.Payment;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.order.WorkItem;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The {@link OrderRepository} contract. Every implementation extends this class, so the in-memory fake the scenarios
 * run on and the storage adapter behave the same.
 *
 * <p>Implementations with foreign keys store the rows these constants point to before each test: the customer
 * {@link #CUSTOMER}, the user {@link #BY}, the service types {@link #SERVICE_TYPE} and {@link #OTHER_SERVICE_TYPE}, and
 * the spare {@link #SPARE}.
 */
public abstract class OrderRepositoryContract {

    protected static final CustomerId CUSTOMER =
            new CustomerId(UUID.fromString("6f1c2a3e-0000-4000-8000-000000000001"));
    protected static final UserId BY = new UserId(UUID.fromString("6f1c2a3e-0000-4000-8000-000000000002"));
    protected static final long SERVICE_TYPE = 7;
    protected static final long OTHER_SERVICE_TYPE = 8;
    protected static final long SPARE = 42;

    private static final Instant AT = Instant.parse("2026-12-05T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 5);

    /** A new, empty repository for each test. */
    protected abstract OrderRepository repository();

    @Test
    void savedOrderIsFoundAsSaved() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);

        orders.save(order);

        RepairOrder found = orders.get(order.id());
        assertThat(found.snapshot()).isEqualTo(savedAs(order, 1));
    }

    @Test
    void aFullOrderIsRestoredAsSaved() {
        OrderRepository orders = repository();
        Instant at = Instant.parse("2026-12-05T10:00:00.123456789Z");
        RepairOrder order = newOrder(orders);
        order.startDiagnosis(BY, at);
        order.recordDiagnosis(0, "Worn brake pads, loose chain", new Money(1500), BY, at);
        WorkItem brakes = order.addWorkItem(
                SERVICE_TYPE, new Money(3000), List.of(new PartLine(SPARE, 2, new Money(1250))), BY, at);
        WorkItem chain = order.addWorkItem(OTHER_SERVICE_TYPE, new Money(2000), List.of(), BY, at);
        WorkItem wash = order.addWorkItem(SERVICE_TYPE, new Money(500), List.of(), BY, at);
        orders.save(order);

        RepairOrder loaded = orders.get(order.id());
        loaded.submitEstimate(ApprovalPolicy.ALWAYS_ASK, BY, at.plusSeconds(60));
        loaded.changeWorkItem(
                wash.id(), WorkItemStatus.CREATED, WorkItemAction.CANCEL, loaded.version(), BY, at.plusSeconds(120));
        loaded.approveEstimate(loaded.version(), ApprovalChannel.PHONE, "Anna Petrova", BY, at.plusSeconds(180));
        loaded.changeWorkItem(
                brakes.id(),
                WorkItemStatus.CREATED,
                WorkItemAction.WAIT_FOR_PARTS,
                loaded.version(),
                BY,
                at.plusSeconds(240));
        loaded.changeWorkItem(
                chain.id(),
                WorkItemStatus.CREATED,
                WorkItemAction.WAIT_FOR_PARTS,
                loaded.version(),
                BY,
                at.plusSeconds(300));
        orders.save(loaded);

        RepairOrder found = orders.get(order.id());
        assertThat(found.status()).isEqualTo(OrderStatus.WAITING_FOR_PARTS);
        assertThat(found.snapshot()).isEqualTo(savedAs(loaded, 2));
    }

    @Test
    void dueDateMovesAreAppendedAcrossSaves() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        LocalDate original = order.dueDate();
        LocalDate first = LocalDate.of(2027, 1, 15);
        LocalDate second = first.minusDays(1);
        Instant movedAt = AT.plusNanos(123_456_789);
        order.changeDueDate(order.dueDate(), first, TODAY, BY, movedAt);
        orders.save(order);

        RepairOrder loaded = orders.get(order.id());
        assertThat(loaded.activities()).containsExactly(new DueDateMoved(original, first, BY, movedAt));
        loaded.changeDueDate(loaded.dueDate(), second, TODAY, BY, movedAt.plusSeconds(60));
        orders.save(loaded);

        RepairOrder found = orders.get(order.id());
        assertThat(found.dueDate()).isEqualTo(second);
        assertThat(found.activities())
                .containsExactly(
                        new DueDateMoved(original, first, BY, movedAt),
                        new DueDateMoved(first, second, BY, movedAt.plusSeconds(60)));
        assertThat(found.snapshot()).isEqualTo(savedAs(loaded, 2));
    }

    @Test
    void aReplacedDiagnosisIsKept() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        order.startDiagnosis(BY, AT);
        order.recordDiagnosis(0, "Worn brake pads", new Money(500), BY, AT);
        orders.save(order);

        RepairOrder loaded = orders.get(order.id());
        loaded.recordDiagnosis(1, "Bent rotor", Money.ZERO, BY, AT.plusSeconds(60));
        orders.save(loaded);

        assertThat(orders.get(order.id()).activities())
                .containsExactly(new DiagnosisReplaced(
                        new DiagnosticReport("Worn brake pads", new Money(500), BY, AT), BY, AT.plusSeconds(60)));
    }

    @Test
    void dueDateMoveAndExtraWorkApprovalAreBothKeptAcrossSaves() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        LocalDate original = order.dueDate();
        LocalDate moved = LocalDate.of(2027, 1, 15);
        Instant movedAt = AT.plusSeconds(240).plusNanos(123_456_789);
        Instant proposedAt = AT.plusSeconds(300);
        Instant approvedAt = AT.plusSeconds(360);
        order.startDiagnosis(BY, AT);
        order.recordDiagnosis(0, "Worn brake pads", Money.ZERO, BY, AT);
        order.addWorkItem(SERVICE_TYPE, new Money(3000), List.of(), BY, AT);
        order.submitEstimate(ApprovalPolicy.ALWAYS_ASK, BY, AT.plusSeconds(60));
        order.approveEstimate(order.version(), ApprovalChannel.PHONE, "Anna Petrova", BY, AT.plusSeconds(120));
        order.changeDueDate(order.dueDate(), moved, TODAY, BY, movedAt);
        WorkItem extra = order.proposeExtraWork(
                OTHER_SERVICE_TYPE,
                new Money(500),
                List.of(new PartLine(SPARE, 1, new Money(1250))),
                ApprovalPolicy.ALWAYS_ASK,
                BY,
                proposedAt);
        orders.save(order);

        RepairOrder loaded = orders.get(order.id());
        assertThat(loaded.activities()).containsExactly(new DueDateMoved(original, moved, BY, movedAt));
        assertThat(loaded.item(extra.id()).status()).isEqualTo(WorkItemStatus.PROPOSED);
        assertThat(loaded.item(extra.id()).approval()).isEmpty();
        loaded.approveExtraWork(extra.id(), ApprovalChannel.MESSENGER, "Anna Petrova", BY, approvedAt);
        orders.save(loaded);

        RepairOrder found = orders.get(order.id());
        assertThat(found.dueDate()).isEqualTo(moved);
        assertThat(found.activities()).containsExactly(new DueDateMoved(original, moved, BY, movedAt));
        assertThat(found.item(extra.id()).status()).isEqualTo(WorkItemStatus.CREATED);
        assertThat(found.item(extra.id()).approval())
                .contains(new Approval(ApprovalChannel.MESSENGER, "Anna Petrova", new Money(1750), BY, approvedAt));
        assertThat(found.snapshot()).isEqualTo(savedAs(loaded, 2));
    }

    @Test
    void autoApprovedOrderKeepsAnApprovalWithoutApprover() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        order.startDiagnosis(BY, AT);
        order.recordDiagnosis(0, "Flat tyre", Money.ZERO, BY, AT);
        order.addWorkItem(SERVICE_TYPE, new Money(800), List.of(), BY, AT);
        order.submitEstimate(new ApprovalPolicy(new Money(1000)), BY, AT);

        orders.save(order);

        RepairOrder found = orders.get(order.id());
        assertThat(found.approval()).hasValueSatisfying(approval -> {
            assertThat(approval.channel()).isEqualTo(ApprovalChannel.AUTOMATIC);
            assertThat(approval.approvedBy()).isNull();
        });
        assertThat(found.snapshot()).isEqualTo(savedAs(order, 1));
    }

    @Test
    void cancelledOrderKeepsTheReason() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        order.cancel(order.version(), "Customer took the bike back", BY, AT);

        orders.save(order);

        assertThat(orders.get(order.id()).history().getLast().note()).isEqualTo("Customer took the bike back");
    }

    @Test
    void unknownOrderIsNotFound() {
        OrderRepository orders = repository();
        OrderId unknown = OrderId.newId();

        assertThat(orders.find(unknown)).isEmpty();
        assertThatThrownBy(() -> orders.get(unknown))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.notFound"));
    }

    @Test
    void everySaveIncreasesTheStoredVersion() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        orders.save(order);

        RepairOrder loaded = orders.get(order.id());
        loaded.startDiagnosis(BY, AT);
        orders.save(loaded);

        RepairOrder reloaded = orders.get(order.id());
        assertThat(reloaded.version()).isEqualTo(2);
        assertThat(reloaded.status()).isEqualTo(OrderStatus.DIAGNOSIS);
    }

    @Test
    void orderChangedBySomeoneElseSinceLoadingIsNotOverwritten() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        orders.save(order);
        RepairOrder loadedEarlier = orders.get(order.id());
        RepairOrder loadedLater = orders.get(order.id());
        loadedLater.startDiagnosis(BY, AT);
        orders.save(loadedLater);

        loadedEarlier.changeDueDate(loadedEarlier.dueDate(), TODAY.plusDays(5), TODAY, BY, AT);
        loadedEarlier.cancel(loadedEarlier.version(), "Customer took the bike back", BY, AT);

        assertThatThrownBy(() -> orders.save(loadedEarlier))
                .isInstanceOf(StaleDataException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.stale"));
        RepairOrder found = orders.get(order.id());
        assertThat(found.status()).isEqualTo(OrderStatus.DIAGNOSIS);
        assertThat(found.dueDate()).isEqualTo(order.dueDate());
        assertThat(found.activities()).isEmpty();
    }

    @Test
    void newOrderCannotReplaceAStoredOne() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        orders.save(order);

        assertThatThrownBy(() -> orders.save(order)).isInstanceOf(StaleDataException.class);
        assertThat(orders.get(order.id()).version()).isEqualTo(1);
    }

    @Test
    void numbersCountUpWithinAYearAndRestartInTheNext() {
        OrderRepository orders = repository();

        assertThat(orders.nextNumber(Year.of(2026))).isEqualTo(new OrderNumber(2026, 1));
        assertThat(orders.nextNumber(Year.of(2026))).isEqualTo(new OrderNumber(2026, 2));
        assertThat(orders.nextNumber(Year.of(2027))).isEqualTo(new OrderNumber(2027, 1));
    }

    @Test
    void paymentsAreAppendedAndRestored() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        orders.save(order);
        Payment deposit = new Payment(
                PaymentKind.PAYMENT, new Money(2_000), PaymentMethod.TRANSFER, "0042", "By the sister", BY, AT);
        Payment takenBack =
                new Payment(PaymentKind.CORRECTION, new Money(500), PaymentMethod.CASH, null, "Too much", BY, AT);

        for (Payment payment : List.of(deposit, takenBack)) {
            RepairOrder stored = orders.get(order.id());
            stored.recordPayment(stored.version(), payment);
            orders.save(stored);
        }

        assertThat(orders.get(order.id()).payments()).containsExactly(deposit, takenBack);
    }

    private static RepairOrder newOrder(OrderRepository orders) {
        return RepairOrder.accept(
                orders.nextNumber(Year.of(2026)),
                CUSTOMER,
                new SubjectId(UUID.randomUUID()),
                "Squeaky brakes",
                new IntakeNotes("Scratched frame", "Charger, key"),
                TODAY.plusDays(2),
                TODAY,
                BY,
                AT);
    }

    /** The snapshot a successful save of {@code order} leaves in storage. */
    private static RepairOrder.Snapshot savedAs(RepairOrder order, long version) {
        RepairOrder.Snapshot saved = order.snapshot();
        return new RepairOrder.Snapshot(
                saved.id(),
                saved.number(),
                saved.customerId(),
                saved.subjectId(),
                saved.complaint(),
                saved.intake(),
                saved.dueDate(),
                saved.diagnosis(),
                saved.approval(),
                saved.items(),
                saved.history(),
                saved.activities(),
                saved.payments(),
                version);
    }
}

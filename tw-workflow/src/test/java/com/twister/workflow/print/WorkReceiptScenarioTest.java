package com.twister.workflow.print;

import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.OWNER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Permission;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.workshop.PaperFormat;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.order.AddWorkItem;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.workshop.ChangeWorkshop;
import java.time.LocalDateTime;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Anna collects her bike: the desk prints what was done and what it cost, before or after the handover. */
class WorkReceiptScenarioTest {

    private final PrintTestWorkflow workflow = new PrintTestWorkflow();
    private final TestWorkflow orders = workflow.intake.orders;
    private OrderId order;

    @BeforeEach
    void annasBikeIsInDiagnosis() {
        orders.session.switchTo(OWNER);
        CustomerId anna = workflow.intake.customer("Petrova", "Anna", "+375291234567");
        VehicleId bike = workflow.intake.vehicle(anna, "Blue Merida");
        order = workflow.intake.order(anna, bike, "Brakes squeal");
        orders.startDiagnosis.handle(new StartDiagnosis(order));
    }

    @Test
    void theReceiptListsTheFinishedWorkWithItsPartsAndTheMoney() {
        setUpWorkshop();
        diagnosis(500);
        WorkItemId brakes = orders.addWorkItem.handle(
                new AddWorkItem(order, 1, new Money(3_000), List.of(new PartLine(1, 2, new Money(1_250)))));
        WorkItemId dropped = orders.addItem(order, 9_000);
        repair(brakes, dropped);
        orders.pay(order, 4_000);
        orders.handOver(order);

        WorkReceipt receipt = receipt();

        assertThat(receipt.workshop().name()).isEqualTo("Spitsa");
        assertThat(receipt.warranty()).isEqualTo("30 days.");
        assertThat(receipt.currency()).isEqualTo(Currency.getInstance("BYN"));
        assertThat(receipt.paperFormat()).isEqualTo(PaperFormat.ROLL_80);
        assertThat(receipt.number()).isEqualTo(new OrderNumber(2026, 1));
        assertThat(receipt.customerName()).isEqualTo("Petrova Anna");
        assertThat(receipt.customerPhone()).isEqualTo("+375291234567");
        assertThat(receipt.vehicleName()).isEqualTo("Blue Merida");
        assertThat(receipt.complaint()).isEqualTo("Brakes squeal");
        assertThat(receipt.acceptedAt()).isEqualTo(LocalDateTime.of(2026, 12, 5, 10, 0));
        assertThat(receipt.handedOverAt()).isEqualTo(LocalDateTime.of(2026, 12, 5, 10, 0));
        assertThat(receipt.jobs()).singleElement().satisfies(job -> {
            assertThat(job.labour()).isEqualTo(new Money(3_000));
            assertThat(job.parts()).singleElement().satisfies(part -> {
                assertThat(part.quantity()).isEqualTo(2);
                assertThat(part.unitPrice()).isEqualTo(new Money(1_250));
                assertThat(part.total()).isEqualTo(new Money(2_500));
            });
        });
        assertThat(receipt.diagnosisFee()).isEqualTo(new Money(500));
        assertThat(receipt.balance().charged()).isEqualTo(new Money(6_000));
        assertThat(receipt.balance().paid()).isEqualTo(new Money(4_000));
        assertThat(receipt.balance().due()).isEqualTo(new Money(2_000));
    }

    // The customer pays with the amount in front of them.
    @Test
    void theReceiptIsReadyBeforeTheHandover() {
        diagnosis(0);
        repair(orders.addItem(order, 3_000), null);

        WorkReceipt receipt = receipt();

        assertThat(receipt.handedOverAt()).isNull();
        assertThat(receipt.diagnosisFee()).isNull();
        assertThat(receipt.balance().due()).isEqualTo(new Money(3_000));
        // The owner has not filled in the workshop yet.
        assertThat(receipt.workshop()).isNull();
        assertThat(receipt.warranty()).isNull();
        assertThat(receipt.currency()).isNull();
    }

    @Test
    void anOrderClosedWithoutRepairChargesTheDiagnosisOnly() {
        diagnosis(500);
        orders.closeWithoutRepair.handle(new CloseWithoutRepair(order));

        WorkReceipt receipt = receipt();

        assertThat(receipt.jobs()).isEmpty();
        assertThat(receipt.diagnosisFee()).isEqualTo(new Money(500));
        assertThat(receipt.balance().charged()).isEqualTo(new Money(500));
    }

    @Test
    void unfinishedWorkHasNoReceipt() {
        assertThatThrownBy(this::receipt).extracting("messageKey").isEqualTo("print.work.notFinished");
        orders.cancel(order, "Changed their mind");
        assertThatThrownBy(this::receipt).extracting("messageKey").isEqualTo("print.work.notFinished");
    }

    @Test
    void withoutTheRightToViewOrdersOrWithoutTheOrderNothingIsRead() {
        var denying = new ShowWorkReceiptHandler(
                orders.queries,
                workflow.intake.vehicles,
                workflow.workshop.settings,
                orders.session,
                (actor, permission) -> permission != Permission.ORDER_VIEW,
                orders.clock);

        assertThatThrownBy(() -> denying.handle(new ShowWorkReceipt(order))).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> workflow.workReceipt.handle(new ShowWorkReceipt(new OrderId(UUID.randomUUID()))))
                .isInstanceOf(NotFoundException.class);
    }

    private WorkReceipt receipt() {
        orders.session.switchTo(FRONT_DESK);
        return workflow.workReceipt.handle(new ShowWorkReceipt(order));
    }

    private void diagnosis(long fee) {
        orders.recordDiagnosis.handle(new RecordDiagnosis(order, 0, "Worn pads", new Money(fee)));
    }

    private void repair(WorkItemId finished, WorkItemId cancelled) {
        orders.submitEstimate.handle(new SubmitEstimate(order));
        orders.approveEstimate.handle(
                new ApproveEstimate(order, orders.stored(order).version(), ApprovalChannel.PHONE, "Anna"));
        if (cancelled != null) {
            orders.move(order, cancelled, WorkItemAction.CANCEL);
        }
        orders.move(order, finished, WorkItemAction.START);
        orders.move(order, finished, WorkItemAction.FINISH);
    }

    private void setUpWorkshop() {
        workflow.workshop.change.handle(new ChangeWorkshop(
                "Spitsa",
                null,
                null,
                null,
                null,
                null,
                null,
                "30 days.",
                PaperFormat.ROLL_80,
                Currency.getInstance("BYN"),
                0));
    }
}

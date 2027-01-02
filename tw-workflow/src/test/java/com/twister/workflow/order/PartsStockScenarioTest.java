package com.twister.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.reference.Spare;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.stock.StockMovement;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.stock.PartShortage;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Finished work takes its parts off the stock, reopened work puts them back (#248). */
class PartsStockScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();
    private final long pads = spare("Brake pads", 5);
    private final long cable = spare("Cable", 1);

    @Test
    void finishedWorkTakesItsPartsAndReopenedWorkPutsThemBack() {
        OrderId id = inRepair(part(pads, 2), part(cable, 1));
        WorkItemId item = onlyItem(id);
        workflow.session.switchTo(SwitchableActor.MECHANIC);

        move(id, WorkItemAction.START);
        assertThat(stock(pads)).isEqualTo(5);

        assertThat(move(id, WorkItemAction.FINISH)).isEmpty();
        assertThat(stock(pads)).isEqualTo(3);
        assertThat(stock(cable)).isZero();

        reopen(id);
        assertThat(stock(pads)).isEqualTo(5);
        assertThat(stock(cable)).isEqualTo(1);

        var by = SwitchableActor.MECHANIC.userId();
        assertThat(workflow.stockMovements.of(item))
                .containsExactly(
                        new StockMovement(pads, item, -2, 0, by, TestWorkflow.NOW),
                        new StockMovement(cable, item, -1, 0, by, TestWorkflow.NOW),
                        new StockMovement(pads, item, 2, 0, by, TestWorkflow.NOW),
                        new StockMovement(cable, item, 1, 0, by, TestWorkflow.NOW));

        // The second time round takes them once more, not twice, and gives back only that.
        move(id, WorkItemAction.FINISH);
        assertThat(stock(pads)).isEqualTo(3);
        reopen(id);
        assertThat(stock(pads)).isEqualTo(5);
    }

    @Test
    void aShortageWarnsAndOnlyWhatWasThereComesBack() {
        OrderId id = inRepair(part(cable, 2), part(pads, 1), part(cable, 1));
        move(id, WorkItemAction.START);

        // Two lines of one spare are one shortage.
        assertThat(move(id, WorkItemAction.FINISH)).containsExactly(new PartShortage("Cable", 3, 1));

        assertThat(workflow.stored(id).item(onlyItem(id)).status()).isEqualTo(WorkItemStatus.DONE);
        assertThat(stock(cable)).isZero();
        assertThat(stock(pads)).isEqualTo(4);

        reopen(id);
        assertThat(stock(cable)).isEqualTo(1);
        assertThat(stock(pads)).isEqualTo(5);
    }

    @Test
    void aSpareNeverCountedHasNothingToTake() {
        long bolt = workflow.spares.save(Spare.builder().name("Bolt").build()).getId();
        OrderId id = inRepair(part(bolt, 4));
        move(id, WorkItemAction.START);

        assertThat(move(id, WorkItemAction.FINISH)).containsExactly(new PartShortage("Bolt", 4, 0));
        reopen(id);

        assertThat(workflow.spares.findById(bolt).orElseThrow().getWarehouseQuantity())
                .isNull();
    }

    @Test
    void aCountByTheOwnerInBetweenStays() {
        OrderId id = inRepair(part(pads, 2));
        move(id, WorkItemAction.START);
        move(id, WorkItemAction.FINISH);
        Spare counted = workflow.spares.findById(pads).orElseThrow();
        counted.setWarehouseQuantity(10);
        workflow.spares.save(counted);

        reopen(id);

        assertThat(stock(pads)).isEqualTo(12);
    }

    @Test
    void aRetiredSpareIsWrittenOffToo() {
        OrderId id = inRepair(part(pads, 2));
        move(id, WorkItemAction.START);
        Spare retired = workflow.spares.findById(pads).orElseThrow();
        retired.setRetired(true);
        workflow.spares.save(retired);

        move(id, WorkItemAction.FINISH);

        assertThat(stock(pads)).isEqualTo(3);
        assertThat(workflow.spares.findById(pads).orElseThrow().isRetired()).isTrue();
    }

    @Test
    void cancelledWorkTakesNothingAndDoneWorkOfACancelledOrderKeepsItsParts() {
        OrderId cancelled = inRepair(part(pads, 2));
        move(cancelled, WorkItemAction.CANCEL);
        assertThat(stock(pads)).isEqualTo(5);

        OrderId id = diagnosed(part(pads, 2));
        workflow.addItem(id, 1_000);
        approve(id);
        move(id, WorkItemAction.START);
        move(id, WorkItemAction.FINISH);
        workflow.cancel(id, "Customer took the bike away");

        assertThat(stock(pads)).isEqualTo(3);
    }

    @Test
    void aRefusedMoveLeavesTheStockAlone() {
        OrderId id = inRepair(part(pads, 2));
        move(id, WorkItemAction.START);
        move(id, WorkItemAction.FINISH);

        // A second click on a card that still shows the item in progress.
        assertThatThrownBy(() -> workflow.changeWorkItem.handle(new ChangeWorkItemStatus(
                        id,
                        onlyItem(id),
                        WorkItemStatus.IN_PROGRESS,
                        WorkItemAction.FINISH,
                        workflow.stored(id).version())))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> workflow.reopenWorkItem.handle(
                        new ReopenWorkItem(id, onlyItem(id), workflow.stored(id).version() - 1, "Squeaks")))
                .isInstanceOf(DomainException.class);

        assertThat(stock(pads)).isEqualTo(3);
        assertThat(workflow.stockMovements.of(onlyItem(id))).hasSize(1);
    }

    private OrderId inRepair(PartLine... parts) {
        OrderId id = diagnosed(parts);
        approve(id);
        return id;
    }

    private OrderId diagnosed(PartLine... parts) {
        OrderId id = workflow.diagnosedOrder();
        workflow.addWorkItem.handle(new AddWorkItem(id, 1, new Money(1_000), List.of(parts)));
        return id;
    }

    private void approve(OrderId id) {
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Olga"));
    }

    private List<PartShortage> move(OrderId id, WorkItemAction action) {
        RepairOrder order = workflow.stored(id);
        WorkItemId item = onlyItem(id);
        return workflow.changeWorkItem.handle(
                new ChangeWorkItemStatus(id, item, order.item(item).status(), action, order.version()));
    }

    private void reopen(OrderId id) {
        workflow.reopenWorkItem.handle(
                new ReopenWorkItem(id, onlyItem(id), workflow.stored(id).version(), "Still squeaks"));
    }

    private WorkItemId onlyItem(OrderId id) {
        return workflow.stored(id).items().getFirst().id();
    }

    private long spare(String name, int inStock) {
        return workflow.spares
                .save(Spare.builder().name(name).warehouseQuantity(inStock).build())
                .getId();
    }

    private int stock(long spare) {
        return workflow.spares.findById(spare).orElseThrow().getWarehouseQuantity();
    }

    private static PartLine part(long spare, int quantity) {
        return new PartLine(spare, quantity, new Money(500));
    }
}

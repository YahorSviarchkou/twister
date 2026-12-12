package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.WorkItem;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.PriceListTestWorkflow;
import com.twister.workflow.reference.ServiceTypeRow;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.SpareRow;
import com.twister.workflow.stock.StockTestWorkflow;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class WorkItemDialogViewModelTest {

    private final TestWorkflow workflow = new TestWorkflow();
    private final PriceListTestWorkflow priceList = new PriceListTestWorkflow(workflow.session);
    private final StockTestWorkflow stock = new StockTestWorkflow(workflow.session);
    private final WorkItemDialogViewModel model = new WorkItemDialogViewModel(
            priceList.list,
            stock.list,
            workflow.addWorkItem,
            workflow.proposeExtraWork,
            new DirectBackground(),
            new FxMessages(new StaticMessageSource(), Locale.US));
    private OrderId order;
    private long chainReplacement;
    private long chain;

    @BeforeEach
    void ownerFilledThePriceListAndTheStock() {
        chainReplacement = priceList.add.handle(new AddServiceType("Chain replacement", null, new Money(15_00)));
        priceList.add.handle(new AddServiceType("Hub service", null, new Money(30_00)));
        chain = stock.add.handle(new AddSpare("Chain X9", null, null, null, new Money(17_50), 3));
        order = workflow.diagnosedOrder();
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        model.prepare(order, OrderStatus.DIAGNOSIS, WorkItemDialogViewModel.Mode.ESTIMATE);
        model.load();
    }

    @Test
    void picksAServiceAndPartsAtTheirPricesAndAddsTheItem() {
        model.serviceProperty().set(service(chainReplacement));
        assertThat(model.labourProperty().get()).isEqualTo("15.00");

        model.addPart(spare(chain));
        model.addPart(spare(chain));

        assertThat(model.parts()).singleElement().satisfies(part -> {
            assertThat(part.quantityProperty().get()).isEqualTo("2");
            assertThat(part.unitPriceProperty().get()).isEqualTo("17.50");
            assertThat(part.totalProperty().get()).isEqualTo(new Money(35_00));
        });
        assertThat(model.totalProperty().get()).isEqualTo(new Money(50_00));

        // A regular customer gets the chain cheaper and the labour is less.
        model.parts().getFirst().unitPriceProperty().set("16");
        model.labourProperty().set("12.5");
        assertThat(model.totalProperty().get()).isEqualTo(new Money(44_50));

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        WorkItem item = workflow.stored(order).items().getFirst();
        assertThat(model.added()).isEqualTo(item.id());
        assertThat(item.status()).isEqualTo(WorkItemStatus.CREATED);
        assertThat(item.serviceTypeId()).isEqualTo(chainReplacement);
        assertThat(item.labour()).isEqualTo(new Money(12_50));
        assertThat(item.parts()).containsExactly(new PartLine(chain, 2, new Money(16_00)));
    }

    @Test
    void aQuantityBelowOneIsNoQuantity() {
        model.serviceProperty().set(service(chainReplacement));
        model.addPart(spare(chain));

        model.parts().getFirst().quantityProperty().set("0");
        model.save();

        assertThat(model.totalProperty().get()).isNull();
        assertThat(model.errorKeyProperty().get()).isEqualTo("workItemDialog.quantity.invalid");
        assertThat(workflow.stored(order).items()).isEmpty();
    }

    @Test
    void aRemovedPartIsNotAdded() {
        model.serviceProperty().set(service(chainReplacement));
        model.addPart(spare(chain));

        model.removePart(model.parts().getFirst());
        model.save();

        assertThat(model.totalProperty().get()).isEqualTo(new Money(15_00));
        assertThat(workflow.stored(order).items().getFirst().parts()).isEmpty();
    }

    @Test
    void theServiceComesFromThePriceList() {
        model.labourProperty().set("10");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("workItemDialog.service.missing");
    }

    @Test
    void theFrontDeskMayNotAddWork() {
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        model.serviceProperty().set(service(chainReplacement));

        model.save();

        assertThat(model.savedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
    }

    @Test
    void inTheRepairTheItemIsProposedAsExtraWork() {
        OrderId repaired = inRepair();
        model.prepare(repaired, OrderStatus.IN_PROGRESS, WorkItemDialogViewModel.Mode.EXTRA_WORK);
        assertThat(model.mode()).isEqualTo(WorkItemDialogViewModel.Mode.EXTRA_WORK);
        model.serviceProperty().set(service(chainReplacement));
        model.addPart(spare(chain));

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        WorkItem item = workflow.stored(repaired).items().getLast();
        assertThat(model.added()).isEqualTo(item.id());
        assertThat(item.status()).isEqualTo(WorkItemStatus.PROPOSED);
        assertThat(item.total()).isEqualTo(new Money(32_50));
    }

    @Test
    void extraWorkDialogUsesTheStatusFromWhenItOpened() {
        OrderId repaired = inRepair();
        model.prepare(repaired, OrderStatus.IN_PROGRESS, WorkItemDialogViewModel.Mode.EXTRA_WORK);
        var original = workflow.stored(repaired).items().getFirst().id();
        workflow.move(repaired, original, WorkItemAction.WAIT_FOR_PARTS);
        model.serviceProperty().set(service(chainReplacement));

        model.save();

        assertThat(model.savedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(workflow.stored(repaired).items()).hasSize(1);
    }

    @Test
    void extraWorkIsNotAddedToTheEstimateOnceTheOrderLeftTheRepair() {
        model.prepare(order, OrderStatus.DIAGNOSIS, WorkItemDialogViewModel.Mode.EXTRA_WORK);
        model.serviceProperty().set(service(chainReplacement));

        model.save();

        assertThat(model.savedProperty().get()).isFalse();
        assertThat(model.added()).isNull();
        assertThat(model.errorKeyProperty().get()).isEqualTo("order.extraWork.notInWork");
        assertThat(workflow.stored(order).items()).isEmpty();
    }

    @Test
    void anEstimateJobIsNotProposedOnceTheRepairStarted() {
        OrderId repaired = inRepair();
        model.prepare(repaired, OrderStatus.IN_PROGRESS, WorkItemDialogViewModel.Mode.ESTIMATE);
        model.serviceProperty().set(service(chainReplacement));

        model.save();

        assertThat(model.savedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("order.items.locked");
        assertThat(workflow.stored(repaired).items()).hasSize(1);
    }

    // Set up by the owner, as the mechanic may not accept orders or record the customer's approval.
    private OrderId inRepair() {
        workflow.session.switchTo(SwitchableActor.OWNER);
        OrderId id = workflow.diagnosedOrder();
        workflow.addItem(id, 50_00);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(new ApproveEstimate(id, ApprovalChannel.PHONE, "Ivanova"));
        workflow.session.switchTo(SwitchableActor.MECHANIC);
        return id;
    }

    @Test
    void oneClickStoresOneItemAndTheCardHearsOfItWhenTheUseCaseIsDone() {
        var held = new HeldBackground();
        var slow = new WorkItemDialogViewModel(
                priceList.list,
                stock.list,
                workflow.addWorkItem,
                workflow.proposeExtraWork,
                held,
                new FxMessages(new StaticMessageSource(), Locale.US));
        List<WorkItemId> told = new ArrayList<>();
        slow.whenSaved(told::add);
        slow.prepare(order, OrderStatus.DIAGNOSIS, WorkItemDialogViewModel.Mode.ESTIMATE);
        slow.load();
        held.finishAll();
        slow.serviceProperty()
                .set(slow.serviceChoices().stream()
                        .filter(row -> row.id() == chainReplacement)
                        .findFirst()
                        .orElseThrow());

        slow.save();
        slow.save();

        assertThat(held.waiting()).isOne();
        assertThat(slow.busyProperty().get()).isTrue();
        assertThat(told).isEmpty();

        held.finishAll();

        assertThat(slow.busyProperty().get()).isFalse();
        assertThat(slow.savedProperty().get()).isTrue();
        assertThat(told).containsExactly(slow.added());
        assertThat(workflow.stored(order).items()).hasSize(1);
        slow.save();
        assertThat(held.waiting()).isZero();
    }

    @Test
    void aRefusalLetsThePersonTryAgain() {
        var held = new HeldBackground();
        var slow = new WorkItemDialogViewModel(
                priceList.list,
                stock.list,
                workflow.addWorkItem,
                workflow.proposeExtraWork,
                held,
                new FxMessages(new StaticMessageSource(), Locale.US));
        slow.prepare(order, OrderStatus.DIAGNOSIS, WorkItemDialogViewModel.Mode.EXTRA_WORK);
        slow.load();
        held.finishAll();
        slow.serviceProperty().set(slow.serviceChoices().getFirst());

        slow.save();
        held.finishAll();

        assertThat(slow.busyProperty().get()).isFalse();
        assertThat(slow.errorKeyProperty().get()).isEqualTo("order.extraWork.notInWork");
        slow.save();
        assertThat(held.waiting()).isOne();
    }

    private ServiceTypeRow service(long id) {
        return model.serviceChoices().stream()
                .filter(row -> row.id() == id)
                .findFirst()
                .orElseThrow();
    }

    private SpareRow spare(long id) {
        List<SpareRow> choices = model.spareChoices();
        return choices.stream().filter(row -> row.id() == id).findFirst().orElseThrow();
    }
}

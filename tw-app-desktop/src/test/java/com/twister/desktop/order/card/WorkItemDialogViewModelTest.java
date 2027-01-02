package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.reference.ServiceTypeDialogViewModel;
import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.stock.SpareDialogViewModel;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItem;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.InMemoryOrderRepository;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.PriceListTestWorkflow;
import com.twister.workflow.reference.ServiceTypeRow;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.SpareRow;
import com.twister.workflow.stock.StockTestWorkflow;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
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
            workflow.session,
            workflow.access,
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
        model.prepare(order, WorkItemDialogViewModel.Mode.ESTIMATE);
        model.load();
    }

    @Test
    void totalsWaitForAServiceAndShowAnInvalidAmountHintWhenNeeded() {
        model.labourProperty().set("10");
        assertThat(model.labourTotalProperty().get()).isNull();
        assertThat(model.partsTotalProperty().get()).isNull();
        assertThat(model.totalProperty().get()).isNull();
        assertThat(model.totalHintKeyProperty().get()).isEqualTo("workItemDialog.total.hint.service");

        model.serviceProperty().set(service(chainReplacement));
        assertThat(model.labourTotalProperty().get()).isEqualTo(new Money(15_00));
        assertThat(model.partsTotalProperty().get()).isEqualTo(Money.ZERO);
        assertThat(model.totalProperty().get()).isEqualTo(new Money(15_00));
        assertThat(model.totalHintKeyProperty().get()).isNull();

        model.labourProperty().set("invalid");
        assertThat(model.labourTotalProperty().get()).isNull();
        assertThat(model.partsTotalProperty().get()).isEqualTo(Money.ZERO);
        assertThat(model.totalProperty().get()).isNull();
        assertThat(model.totalHintKeyProperty().get()).isEqualTo("workItemDialog.total.hint.invalid");

        model.serviceProperty().set(null);
        assertThat(model.partsTotalProperty().get()).isNull();
        assertThat(model.totalHintKeyProperty().get()).isEqualTo("workItemDialog.total.hint.service");
    }

    @Test
    void partsTotalSumsEachLineAndRecoversAfterAnInvalidPrice() {
        model.serviceProperty().set(service(chainReplacement));
        model.addPart(spare(chain));
        model.addPart(new SpareRow(99, "Connecting link", null, null, null, new Money(3_25), 5, false, 0));
        assertThat(model.partsTotalProperty().get()).isEqualTo(new Money(20_75));
        assertThat(model.totalProperty().get()).isEqualTo(new Money(35_75));

        var link = model.parts().getLast();
        link.unitPriceProperty().set("invalid");
        assertThat(model.labourTotalProperty().get()).isEqualTo(new Money(15_00));
        assertThat(model.partsTotalProperty().get()).isNull();
        assertThat(model.totalProperty().get()).isNull();
        assertThat(model.totalHintKeyProperty().get()).isEqualTo("workItemDialog.total.hint.invalid");

        link.unitPriceProperty().set("4");
        assertThat(model.partsTotalProperty().get()).isEqualTo(new Money(21_50));
        assertThat(model.totalProperty().get()).isEqualTo(new Money(36_50));
        assertThat(model.totalHintKeyProperty().get()).isNull();
    }

    @Test
    void aServiceWithoutAPriceLeavesTheLabourToBeTyped() {
        model.serviceProperty().set(service(chainReplacement));
        assertThat(model.labourProperty().get()).isEqualTo("15.00");

        model.serviceProperty().set(new ServiceTypeRow(98, "Custom work", null, null, false, 0));

        assertThat(model.labourProperty().get()).isEmpty();
        assertThat(model.totalProperty().get()).isNull();
        assertThat(model.totalHintKeyProperty().get()).isEqualTo("workItemDialog.total.hint.invalid");
    }

    @Test
    void aTotalTooLargeForMoneyIsNoTotalAndIsNotAdded() {
        model.serviceProperty().set(service(chainReplacement));
        model.addPart(spare(chain));
        model.parts().getFirst().unitPriceProperty().set(MoneyFormat.format(new Money(Long.MAX_VALUE), Locale.US));
        assertThat(model.partsTotalProperty().get()).isEqualTo(new Money(Long.MAX_VALUE));
        assertThat(model.totalProperty().get()).isNull();
        assertThat(model.totalHintKeyProperty().get()).isEqualTo("workItemDialog.total.hint.invalid");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("money.tooLarge");
        assertThat(workflow.stored(order).items()).isEmpty();

        model.parts().getFirst().quantityProperty().set("2");
        assertThat(model.parts().getFirst().totalProperty().get()).isNull();
        assertThat(model.partsTotalProperty().get()).isNull();
        assertThat(model.totalHintKeyProperty().get()).isEqualTo("workItemDialog.total.hint.invalid");
    }

    @Test
    void partsThatTogetherAreTooLargeForMoneyAreNoTotal() {
        model.serviceProperty().set(service(chainReplacement));
        model.labourProperty().set("0");
        model.addPart(spare(chain));
        model.addPart(new SpareRow(99, "Connecting link", null, null, null, new Money(3_25), 5, false, 0));
        model.parts().getFirst().unitPriceProperty().set(MoneyFormat.format(new Money(Long.MAX_VALUE), Locale.US));

        assertThat(model.partsTotalProperty().get()).isNull();
        assertThat(model.totalProperty().get()).isNull();
        assertThat(model.totalHintKeyProperty().get()).isEqualTo("workItemDialog.total.hint.invalid");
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
        model.prepare(repaired, WorkItemDialogViewModel.Mode.EXTRA_WORK);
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
    void extraWorkIsStillProposedOnceTheOrderWaitsForParts() {
        OrderId repaired = inRepair();
        model.prepare(repaired, WorkItemDialogViewModel.Mode.EXTRA_WORK);
        var original = workflow.stored(repaired).items().getFirst().id();
        workflow.move(repaired, original, WorkItemAction.WAIT_FOR_PARTS);
        model.serviceProperty().set(service(chainReplacement));

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(workflow.stored(repaired).items()).hasSize(2);
    }

    @Test
    void anOrderSavedMeanwhileKeepsTheTypedItemForAnotherTryAndRefreshesTheCard() {
        var interfering = new InterferingOrders();
        var other = new TestWorkflow(interfering);
        interfering.delegate = other.orders;
        OrderId repaired = other.diagnosedOrder();
        other.addItem(repaired, 50_00);
        other.submitEstimate.handle(new SubmitEstimate(repaired));
        other.approveEstimate.handle(
                new ApproveEstimate(repaired, other.stored(repaired).version(), ApprovalChannel.PHONE, "Ivanova"));
        var dialog = new WorkItemDialogViewModel(
                priceList.list,
                stock.list,
                other.addWorkItem,
                other.proposeExtraWork,
                other.session,
                other.access,
                new DirectBackground(),
                new FxMessages(new StaticMessageSource(), Locale.US));
        List<String> refreshed = new ArrayList<>();
        dialog.whenChangedMeanwhile(() -> refreshed.add("card"));
        dialog.prepare(repaired, WorkItemDialogViewModel.Mode.EXTRA_WORK);
        dialog.load();
        ServiceTypeRow picked = dialog.serviceChoices().stream()
                .filter(row -> row.id() == chainReplacement)
                .findFirst()
                .orElseThrow();
        dialog.serviceProperty().set(picked);
        dialog.labourProperty().set("12.00");
        dialog.addPart(dialog.spareChoices().stream()
                .filter(row -> row.id() == chain)
                .findFirst()
                .orElseThrow());
        interfering.refuseNextSave = true;

        dialog.save();

        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.busyProperty().get()).isFalse();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(refreshed).containsExactly("card");
        assertThat(dialog.serviceProperty().get()).isEqualTo(picked);
        assertThat(dialog.labourProperty().get()).isEqualTo("12.00");
        assertThat(dialog.parts()).hasSize(1);
        assertThat(other.stored(repaired).items()).hasSize(1);

        dialog.save();

        assertThat(dialog.savedProperty().get()).isTrue();
        assertThat(other.stored(repaired).items()).hasSize(2);
    }

    @Test
    void extraWorkIsNotAddedToTheEstimateOnceTheOrderLeftTheRepair() {
        model.prepare(order, WorkItemDialogViewModel.Mode.EXTRA_WORK);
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
        model.prepare(repaired, WorkItemDialogViewModel.Mode.ESTIMATE);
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
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Ivanova"));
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
                workflow.session,
                workflow.access,
                held,
                new FxMessages(new StaticMessageSource(), Locale.US));
        List<WorkItemId> told = new ArrayList<>();
        slow.savedProperty().addListener(saved -> told.add(slow.added()));
        slow.prepare(order, WorkItemDialogViewModel.Mode.ESTIMATE);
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
        assertThat(slow.saveBlocked().get()).isTrue();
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
                workflow.session,
                workflow.access,
                held,
                new FxMessages(new StaticMessageSource(), Locale.US));
        slow.prepare(order, WorkItemDialogViewModel.Mode.EXTRA_WORK);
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

    @Test
    void anEmptyPriceListAndCatalogueShowOnlyOnceTheyAreLoaded() {
        var held = new HeldBackground();
        var empty = emptyChoices(held);

        empty.load();

        assertThat(empty.servicesEmptyProperty().get()).isFalse();
        assertThat(empty.sparesEmptyProperty().get()).isFalse();
        assertThat(empty.saveBlocked().get()).isFalse();

        held.finishAll();

        assertThat(empty.servicesEmptyProperty().get()).isTrue();
        assertThat(empty.sparesEmptyProperty().get()).isTrue();
        assertThat(empty.saveBlocked().get()).isTrue();
        assertThat(model.servicesEmptyProperty().get()).isFalse();
        assertThat(model.sparesEmptyProperty().get()).isFalse();
        assertThat(model.saveBlocked().get()).isFalse();
    }

    @Test
    void onlyThoseWhoManageThePriceListAndTheSparesMayCreateThemFromHere() {
        var empty = emptyChoices(new DirectBackground());
        empty.load();
        assertThat(empty.mayCreateServiceProperty().get()).isFalse();
        assertThat(empty.mayCreateSpareProperty().get()).isFalse();

        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        empty.load();
        assertThat(empty.mayCreateServiceProperty().get()).isFalse();
        assertThat(empty.mayCreateSpareProperty().get()).isFalse();

        workflow.session.switchTo(SwitchableActor.OWNER);
        empty.load();
        assertThat(empty.mayCreateServiceProperty().get()).isTrue();
        assertThat(empty.mayCreateSpareProperty().get()).isTrue();
    }

    @Test
    void aServiceCreatedFromTheEmptyPriceListIsPickedWithItsPrice() {
        var prices = new PriceListTestWorkflow(workflow.session);
        var empty = dialog(prices, new StockTestWorkflow(workflow.session), new DirectBackground());
        workflow.session.switchTo(SwitchableActor.OWNER);
        empty.load();
        var created = new ServiceTypeDialogViewModel(prices.add, prices.change, new DirectBackground(), messages());
        created.nameProperty().set("Brake bleed");
        created.priceProperty().set("22.50");
        created.save();

        empty.reloadChoices(created.stored(), null);

        assertThat(empty.servicesEmptyProperty().get()).isFalse();
        assertThat(empty.saveBlocked().get()).isFalse();
        assertThat(empty.serviceProperty().get().id()).isEqualTo(created.stored());
        assertThat(empty.labourProperty().get()).isEqualTo("22.50");
        assertThat(empty.totalProperty().get()).isEqualTo(new Money(22_50));
    }

    @Test
    void aSpareCreatedFromTheEmptyCatalogueIsPickedButNotAdded() {
        var spares = new StockTestWorkflow(workflow.session);
        var empty = dialog(priceList, spares, new DirectBackground());
        workflow.session.switchTo(SwitchableActor.OWNER);
        empty.load();
        assertThat(empty.sparesEmptyProperty().get()).isTrue();
        var created = new SpareDialogViewModel(
                spares.choices,
                spares.add,
                spares.change,
                spares.addType,
                spares.addBrand,
                new DirectBackground(),
                messages());
        created.nameProperty().set("Brake pads");
        created.priceProperty().set("8");
        created.quantityProperty().set("4");
        created.save();

        empty.reloadChoices(null, created.stored());

        assertThat(empty.sparesEmptyProperty().get()).isFalse();
        assertThat(empty.spareProperty().get().id()).isEqualTo(created.stored());
        assertThat(empty.parts()).isEmpty();
    }

    // The price list and the spares catalogue of a new workshop, for the mechanic signed in by the set-up.
    private WorkItemDialogViewModel emptyChoices(Background background) {
        return dialog(new PriceListTestWorkflow(workflow.session), new StockTestWorkflow(workflow.session), background);
    }

    private WorkItemDialogViewModel dialog(
            PriceListTestWorkflow prices, StockTestWorkflow spares, Background background) {
        var dialog = new WorkItemDialogViewModel(
                prices.list,
                spares.list,
                workflow.addWorkItem,
                workflow.proposeExtraWork,
                workflow.session,
                workflow.access,
                background,
                messages());
        dialog.prepare(order, WorkItemDialogViewModel.Mode.ESTIMATE);
        return dialog;
    }

    private static FxMessages messages() {
        return new FxMessages(new StaticMessageSource(), Locale.US);
    }

    /** The stored orders, where someone else saves first when asked to. */
    private static final class InterferingOrders implements OrderRepository {

        private InMemoryOrderRepository delegate;
        private boolean refuseNextSave;

        @Override
        public Optional<RepairOrder> find(OrderId id) {
            return delegate.find(id);
        }

        @Override
        public void save(RepairOrder order) {
            if (refuseNextSave) {
                refuseNextSave = false;
                throw new StaleDataException("order", order.id());
            }
            delegate.save(order);
        }

        @Override
        public OrderNumber nextNumber(Year year) {
            return delegate.nextNumber(year);
        }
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

    // Issue 221: the window stayed busy and could not be closed.
    @Test
    void anUnexpectedFailureLetsThePersonTryAgainOrLeave() {
        var failing = new WorkItemDialogViewModel(
                priceList.list,
                stock.list,
                workflow.addWorkItem,
                workflow.proposeExtraWork,
                workflow.session,
                workflow.access,
                new FailingBackground(),
                new FxMessages(new StaticMessageSource(), Locale.US));
        failing.prepare(order, WorkItemDialogViewModel.Mode.ESTIMATE);
        failing.serviceProperty().set(model.serviceChoices().getFirst());
        failing.labourProperty().set("15");

        failing.save();

        assertThat(failing.errorKeyProperty().get()).isNull();
        assertThat(failing.busyProperty().get()).isFalse();
        assertThat(failing.savedProperty().get()).isFalse();
    }
}

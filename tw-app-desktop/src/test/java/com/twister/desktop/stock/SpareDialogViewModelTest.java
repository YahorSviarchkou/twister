package com.twister.desktop.stock;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.reference.Spare;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareBrand;
import com.twister.workflow.stock.AddSpareType;
import com.twister.workflow.stock.ListSpares;
import com.twister.workflow.stock.SpareChoice;
import com.twister.workflow.stock.SpareRow;
import com.twister.workflow.stock.StockTestWorkflow;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class SpareDialogViewModelTest {

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final StockTestWorkflow workflow = new StockTestWorkflow(session);
    private final SpareDialogViewModel model = new SpareDialogViewModel(
            workflow.choices,
            workflow.add,
            workflow.change,
            workflow.addType,
            workflow.addBrand,
            new DirectBackground(),
            new FxMessages(new StaticMessageSource(), Locale.US));
    private SpareChoice chains;
    private SpareChoice shimano;

    @BeforeEach
    void ownerHasTypesAndBrands() {
        session.actor = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));
        chains = workflow.addType.handle(new AddSpareType("Chains"));
        shimano = workflow.addBrand.handle(new AddSpareBrand("Shimano"));
    }

    @Test
    void tracksMissingFieldsInFormOrder() {
        assertThat(model.missingFieldsProperty().getValue()).containsExactly("spareDialog.name", "spareDialog.price");

        model.quantityProperty().set(" ");
        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly("spareDialog.name", "spareDialog.price", "spareDialog.required.quantity");

        model.nameProperty().set("Brake cable");
        model.priceProperty().set("0");
        model.quantityProperty().set("0");
        assertThat(model.missingFieldsProperty().getValue()).isEmpty();

        model.quantityProperty().set("-1");
        assertThat(model.missingFieldsProperty().getValue()).isEmpty();
    }

    @Test
    void picksAKnownTypeInAnyCaseAndAddsANewBrand() {
        model.load();
        assertThat(model.typeNames()).containsExactly("Chains");

        model.nameProperty().set("Chain X9");
        model.typeNameProperty().set("chains ");
        model.brandNameProperty().set("KMC");
        model.priceProperty().set("1,750.50");
        model.quantityProperty().set(" 12 ");
        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(model.stored()).isOne();
        SpareChoice kmc = new SpareChoice(2, "KMC");
        assertThat(spares())
                .containsExactly(new SpareRow(1, "Chain X9", chains, kmc, null, new Money(175_050), 12, false));
        assertThat(workflow.types.count()).isOne();
    }

    @Test
    void editsASpareWithoutTypeOrBrand() {
        long chain = workflow.add.handle(new AddSpare("Chain", chains.id(), shimano.id(), "Old", new Money(2_000), 3));
        model.load();
        model.edit(spares().getFirst());

        assertThat(model.typeNameProperty().get()).isEqualTo("Chains");
        assertThat(model.brandNameProperty().get()).isEqualTo("Shimano");
        assertThat(model.priceProperty().get()).isEqualTo("20.00");
        assertThat(model.quantityProperty().get()).isEqualTo("3");

        model.typeNameProperty().set("");
        model.brandNameProperty().set(" ");
        model.descriptionProperty().set("");
        model.quantityProperty().set("0");
        model.save();

        assertThat(model.stored()).isEqualTo(chain);
        assertThat(spares())
                .containsExactly(new SpareRow(chain, "Chain", null, null, null, new Money(2_000), 0, false));
    }

    @Test
    void aCountOverAStockThatARepairChangedIsAskedForOnceMore() {
        long chain = workflow.add.handle(new AddSpare("Chain", null, null, null, new Money(2_000), 5));
        model.load();
        model.edit(spares().getFirst());
        Spare afterRepair = workflow.spares.findById(chain).orElseThrow();
        afterRepair.setWarehouseQuantity(3);
        workflow.spares.save(afterRepair);

        model.quantityProperty().set("9");
        model.save();

        assertThat(model.savedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("spare.quantity.stale");
        assertThat(model.quantityProperty().get()).isEqualTo("9");
        assertThat(spares()).extracting(SpareRow::stockQuantity).containsExactly(3);

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(spares()).extracting(SpareRow::stockQuantity).containsExactly(9);
    }

    @Test
    void quantityAndPriceMustBeNumbers() {
        model.nameProperty().set("Chain");
        model.priceProperty().set("12");
        model.quantityProperty().set("-1");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("spareDialog.quantity.invalid");

        model.quantityProperty().set("1");
        model.priceProperty().set("twelve");
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("money.invalid");
        assertThat(workflow.spares.count()).isZero();
    }

    @Test
    void refusedSpareKeepsTheNewTypeForTheNextTry() {
        model.load();
        model.typeNameProperty().set("Pads");
        model.priceProperty().set("5");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("spare.name.missing");
        assertThat(model.typeNames()).containsExactly("Chains", "Pads");

        model.nameProperty().set("Brake pads");
        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(workflow.types.count()).isEqualTo(2);
        assertThat(spares().getFirst().type().name()).isEqualTo("Pads");
    }

    @Test
    void spareWithoutAPriceOpensWithAnEmptyPrice() {
        model.edit(new SpareRow(4, "Imported", null, null, null, null, 0, false));

        assertThat(model.priceProperty().get()).isEmpty();
        assertThat(model.typeNameProperty().get()).isEmpty();
        assertThat(model.descriptionProperty().get()).isEmpty();
    }

    @Test
    void choicesNeedSomeoneSignedIn() {
        session.actor = null;

        model.load();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.notSignedIn");
    }

    private List<SpareRow> spares() {
        return workflow.list.handle(new ListSpares(null));
    }

    @Test
    void aDoubleClickAddsTheSpareOnce() {
        var held = new HeldBackground();
        var slow = new SpareDialogViewModel(
                workflow.choices,
                workflow.add,
                workflow.change,
                workflow.addType,
                workflow.addBrand,
                held,
                new FxMessages(new StaticMessageSource(), Locale.US));
        slow.nameProperty().set("Chain X9");
        slow.priceProperty().set("17.50");
        slow.quantityProperty().set("3");

        slow.save();
        slow.save();

        assertThat(held.waiting()).isOne();
        held.finishAll();
        assertThat(slow.savedProperty().get()).isTrue();
    }
}

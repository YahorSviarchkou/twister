package com.twister.workflow.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.reference.Spare;
import com.twister.domain.shared.Money;
import com.twister.payload.SpareFilter;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The owner keeps the spares with their types, brands, prices and stock; everybody looks them up. */
class SpareScenarioTest {

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final StockTestWorkflow workflow = new StockTestWorkflow(session);

    @BeforeEach
    void ownerIsSignedIn() {
        session.actor = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));
    }

    @Test
    void ownerAddsSparesWithNewTypesAndBrandsAndTheFrontDeskFindsThem() {
        SpareChoice chains = workflow.addType.handle(new AddSpareType(" Цепь "));
        SpareChoice pads = workflow.addType.handle(new AddSpareType("Тормозные колодки"));
        SpareChoice shimano = workflow.addBrand.handle(new AddSpareBrand("Shimano"));
        SpareChoice kmc = workflow.addBrand.handle(new AddSpareBrand("KMC"));
        long hg54 = workflow.add.handle(
                new AddSpare("Цепь CN-HG54, 116 зв.", chains.id(), shimano.id(), null, new Money(2_190_00), 6));
        workflow.add.handle(new AddSpare("Цепь X9", chains.id(), kmc.id(), " ", new Money(1_750_00), 3));
        workflow.add.handle(new AddSpare("Колодки B01S", pads.id(), shimano.id(), "Органика", new Money(690_00), 8));
        workflow.add.handle(new AddSpare("Смазка", null, null, null, new Money(890_00), 0));

        session.actor = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));

        assertThat(chains.name()).isEqualTo("Цепь");
        assertThat(workflow.choices.handle(new ListSpareChoices()))
                .isEqualTo(new SpareChoices(List.of(pads, chains), List.of(kmc, shimano)));
        assertThat(workflow.list.handle(new ListSpares(null)))
                .extracting(SpareRow::name)
                .containsExactly("Колодки B01S", "Смазка", "Цепь CN-HG54, 116 зв.", "Цепь X9");
        // Words may match the name, the type and the brand, in any case.
        assertThat(workflow.list.handle(new ListSpares("SHIMANO цепь")))
                .containsExactly(new SpareRow(
                        hg54, "Цепь CN-HG54, 116 зв.", chains, shimano, null, new Money(2_190_00), 6, false, 0));
        assertThat(workflow.list.handle(new ListSpares("колодки")))
                .extracting(SpareRow::name)
                .containsExactly("Колодки B01S");
    }

    @Test
    void theStockOfASpareStoredWithALongDescriptionCanBeCorrected() {
        String page = "d".repeat(2_000);
        var stored = Spare.builder().name("Chain").description(page).build();
        workflow.spares.save(stored);
        long chain =
                workflow.spares.find(SpareFilter.builder().build()).getFirst().getId();

        workflow.change.handle(new ChangeSpare(chain, 0, "Chain", null, null, page, new Money(1), count(3, 0)));

        assertThat(workflow.spares.findById(chain).orElseThrow())
                .returns(3, Spare::getWarehouseQuantity)
                .returns(page, Spare::getDescription);
    }

    @Test
    void changeReplacesTheFormAndKeepsWhatTheFormDoesNotShow() {
        SpareChoice chains = workflow.addType.handle(new AddSpareType("Chains"));
        SpareChoice kmc = workflow.addBrand.handle(new AddSpareBrand("KMC"));
        long chain = workflow.add.handle(new AddSpare("Chain X9", chains.id(), kmc.id(), null, new Money(17_50), 3));
        Spare withSku = workflow.spares.findById(chain).orElseThrow();
        withSku.setSku("X9-116");
        workflow.spares.save(withSku);

        workflow.change.handle(
                new ChangeSpare(chain, 1, "Chain X9, 116 links", null, null, "Silver", new Money(18_00), count(5, 3)));

        Spare stored = workflow.spares.findById(chain).orElseThrow();
        assertThat(stored.getSku()).isEqualTo("X9-116");
        assertThat(stored.getPrice()).isEqualByComparingTo(new BigDecimal("18.00"));
        assertThat(workflow.list.handle(new ListSpares("x9-116")))
                .containsExactly(new SpareRow(
                        chain, "Chain X9, 116 links", null, null, "Silver", new Money(18_00), 5, false, 2));
    }

    @Test
    void spareNeedsAUniqueNameAPriceAndNoNegativeStock() {
        long chain = workflow.add.handle(new AddSpare("Цепь X9", null, null, null, new Money(1), 1));
        long pads = workflow.add.handle(new AddSpare("Колодки", null, null, null, new Money(1), 1));

        assertThatThrownBy(() -> workflow.add.handle(new AddSpare("  ", null, null, null, new Money(1), 1)))
                .extracting("messageKey")
                .isEqualTo("spare.name.missing");
        assertThatThrownBy(() -> workflow.add.handle(new AddSpare("Трос", null, null, null, null, 1)))
                .extracting("messageKey")
                .isEqualTo("spare.price.missing");
        assertThatThrownBy(() -> workflow.add.handle(new AddSpare("Трос", null, null, null, new Money(1), -1)))
                .extracting("messageKey")
                .isEqualTo("spare.quantity.negative");
        assertThatThrownBy(() -> workflow.add.handle(new AddSpare("ЦЕПЬ x9", null, null, null, new Money(1), 1)))
                .extracting("messageKey")
                .isEqualTo("spare.name.taken");
        assertThatThrownBy(() -> workflow.change.handle(
                        new ChangeSpare(pads, 0, "цепь X9", null, null, null, new Money(1), null)))
                .extracting("messageKey")
                .isEqualTo("spare.name.taken");
        assertThatThrownBy(() -> workflow.change.handle(
                        new ChangeSpare(chain, 0, "Цепь X9", null, null, null, new Money(1), count(-1, 1))))
                .extracting("messageKey")
                .isEqualTo("spare.quantity.negative");
        workflow.change.handle(new ChangeSpare(chain, 0, "ЦЕПЬ X9", null, null, null, new Money(1), count(0, 1)));

        assertThat(workflow.spares.count()).isEqualTo(2);
        assertThat(workflow.spares.findById(chain).orElseThrow().getWarehouseQuantity())
                .isZero();
    }

    @Test
    void aFormOpenedBeforeARepairKeepsTheStockAndRefusesANewCount() {
        long chain = workflow.add.handle(new AddSpare("Chain", null, null, null, new Money(1), 5));
        Spare afterRepair = workflow.spares.findById(chain).orElseThrow();
        afterRepair.setWarehouseQuantity(3);
        workflow.spares.save(afterRepair);

        // Only the price was changed.
        workflow.change.handle(new ChangeSpare(chain, 0, "Chain", null, null, null, new Money(2), null));
        assertThat(workflow.list.handle(new ListSpares("chain")))
                .containsExactly(new SpareRow(chain, "Chain", null, null, null, new Money(2), 3, false, 1));

        assertThatThrownBy(() -> workflow.change.handle(
                        new ChangeSpare(chain, 1, "Chain", null, null, null, new Money(3), count(9, 5))))
                .isInstanceOfSatisfying(StaleStockException.class, stale -> {
                    assertThat(stale.messageKey()).isEqualTo("spare.quantity.stale");
                    assertThat(stale.current()).isEqualTo(3);
                });
        assertThat(workflow.list.handle(new ListSpares("chain")))
                .containsExactly(new SpareRow(chain, "Chain", null, null, null, new Money(2), 3, false, 1));

        workflow.change.handle(new ChangeSpare(chain, 1, "Chain", null, null, null, new Money(3), count(9, 3)));
        assertThat(workflow.list.handle(new ListSpares("chain")))
                .containsExactly(new SpareRow(chain, "Chain", null, null, null, new Money(3), 9, false, 2));
    }

    @Test
    void aChangeOfASpareSomebodyElseChangedMeanwhileIsRefused() {
        long chain = workflow.add.handle(new AddSpare("Chain", null, null, null, new Money(1), 5));
        workflow.change.handle(new ChangeSpare(chain, 0, "Chain X9", null, null, null, new Money(2), count(3, 5)));

        // Refused for the details and not for the count, which would only send the owner to the shelf first.
        assertThatThrownBy(() -> workflow.change.handle(
                        new ChangeSpare(chain, 0, "Chain", null, null, "Silver", new Money(1), count(9, 5))))
                .isInstanceOf(StaleDataException.class)
                .hasFieldOrPropertyWithValue("messageKey", "spare.stale");

        assertThat(workflow.list.handle(new ListSpares("")))
                .containsExactly(new SpareRow(chain, "Chain X9", null, null, null, new Money(2), 3, false, 1));
    }

    @Test
    void typeAndBrandMustExist() {
        assertThatThrownBy(() -> workflow.add.handle(new AddSpare("Chain", 7L, null, null, new Money(1), 1)))
                .isInstanceOf(NotFoundException.class)
                .extracting("messageKey")
                .isEqualTo("spareType.notFound");
        assertThatThrownBy(() -> workflow.add.handle(new AddSpare("Chain", null, 7L, null, new Money(1), 1)))
                .extracting("messageKey")
                .isEqualTo("spareBrand.notFound");
        assertThatThrownBy(() ->
                        workflow.change.handle(new ChangeSpare(7, 0, "Chain", null, null, null, Money.ZERO, null)))
                .extracting("messageKey")
                .isEqualTo("spare.notFound");
        assertThat(workflow.spares.count()).isZero();
    }

    @Test
    void typesAndBrandsNeedUniqueNames() {
        workflow.addType.handle(new AddSpareType("Цепь"));
        workflow.addBrand.handle(new AddSpareBrand("Shimano"));

        assertThatThrownBy(() -> workflow.addType.handle(new AddSpareType("ЦЕПЬ")))
                .extracting("messageKey")
                .isEqualTo("spareType.name.taken");
        assertThatThrownBy(() -> workflow.addType.handle(new AddSpareType(null)))
                .extracting("messageKey")
                .isEqualTo("spareType.name.missing");
        assertThatThrownBy(() -> workflow.addBrand.handle(new AddSpareBrand("shimano ")))
                .extracting("messageKey")
                .isEqualTo("spareBrand.name.taken");
        assertThatThrownBy(() -> workflow.addBrand.handle(new AddSpareBrand("")))
                .extracting("messageKey")
                .isEqualTo("spareBrand.name.missing");
        assertThat(workflow.types.count()).isOne();
        assertThat(workflow.brands.count()).isOne();
    }

    @Test
    void spareStoredWithoutPriceOrCountIsListedWithoutThem() {
        workflow.spares.save(Spare.builder().name("Imported").build());

        SpareRow row = workflow.list.handle(new ListSpares(null)).getFirst();

        assertThat(row.price()).isNull();
        assertThat(row.stockQuantity()).isZero();
    }

    @Test
    void aRetiredSpareLeavesTheListsUntilItIsOfferedAgain() {
        long chain = workflow.add.handle(new AddSpare("Chain X9", null, null, null, new Money(17_50), 3));
        workflow.add.handle(new AddSpare("Cassette", null, null, null, new Money(25_00), 1));

        workflow.retire.handle(new RetireSpare(chain, true));
        workflow.retire.handle(new RetireSpare(chain, true));

        assertThat(workflow.list.handle(new ListSpares("")))
                .extracting(SpareRow::name)
                .containsExactly("Cassette");
        assertThat(workflow.list.handle(new ListSpares("chain", true)))
                .containsExactly(new SpareRow(chain, "Chain X9", null, null, null, new Money(17_50), 3, true, 1));
        assertThatThrownBy(() -> workflow.add.handle(new AddSpare("chain x9", null, null, null, new Money(1), 0)))
                .hasFieldOrPropertyWithValue("messageKey", "spare.name.retired");

        // Editing does not offer it again by the way.
        workflow.change.handle(new ChangeSpare(chain, 1, "Chain X9", null, null, null, new Money(18_00), count(2, 3)));
        assertThat(workflow.list.handle(new ListSpares("chain"))).isEmpty();

        workflow.retire.handle(new RetireSpare(chain, false));
        assertThat(workflow.list.handle(new ListSpares("chain"))).hasSize(1);
    }

    private static ChangeSpare.Count count(int stockQuantity, int seen) {
        return new ChangeSpare.Count(stockQuantity, seen);
    }
}

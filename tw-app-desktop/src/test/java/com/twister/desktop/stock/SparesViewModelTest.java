package com.twister.desktop.stock;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.EmptyList;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareBrand;
import com.twister.workflow.stock.ChangeSpare;
import com.twister.workflow.stock.SpareRow;
import com.twister.workflow.stock.StockTestWorkflow;
import java.util.ArrayList;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SparesViewModelTest {

    private static final Actor OWNER = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final StockTestWorkflow workflow = new StockTestWorkflow(session);
    private final SparesViewModel model =
            new SparesViewModel(workflow.list, workflow.retire, session, new RolePermissions(), new DirectBackground());

    @BeforeEach
    void stockHasSpares() {
        session.actor = OWNER;
        long shimano = workflow.addBrand.handle(new AddSpareBrand("Shimano")).id();
        workflow.add.handle(new AddSpare("Цепь CN-HG54", null, shimano, null, new Money(2_190_00), 6));
        workflow.add.handle(new AddSpare("Цепь X9", null, null, null, new Money(1_750_00), 3));
    }

    @Test
    void ownerSeesTheSparesAndMayChangeThem() {
        model.load();

        assertThat(model.spares()).extracting(SpareRow::name).containsExactly("Цепь CN-HG54", "Цепь X9");
        assertThat(model.mayManageProperty().get()).isTrue();
    }

    @Test
    void frontDeskFindsSparesByBrandButMayNotChangeThem() {
        session.actor = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        model.load();
        model.selectedProperty().set(model.spares().getFirst());

        model.queryProperty().set("shimano");

        assertThat(model.spares()).extracting(SpareRow::name).containsExactly("Цепь CN-HG54");
        assertThat(model.selectedProperty().get().name()).isEqualTo("Цепь CN-HG54");
        assertThat(model.mayManageProperty().get()).isFalse();

        model.queryProperty().set("x9");

        assertThat(model.nothingSelected().get()).isTrue();
    }

    @Test
    void anEmptyCatalogueOffersTheOwnerTheFirstSpare() {
        SparesViewModel empty = emptyCatalogue();

        empty.load();

        assertThat(empty.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
        assertThat(empty.mayManageProperty().get()).isTrue();
    }

    @Test
    void frontDeskFindsAnEmptyCatalogueWithoutTheAddAction() {
        session.actor = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        SparesViewModel empty = emptyCatalogue();

        empty.load();

        assertThat(empty.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
        assertThat(empty.mayManageProperty().get()).isFalse();
    }

    @Test
    void aSearchThatMatchesNothingNamesTheTextUntilCleared() {
        model.load();

        assertThat(model.emptyProperty().get()).isNull();

        model.queryProperty().set(" SRAM ");

        assertThat(model.spares()).isEmpty();
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.notFound("SRAM"));

        model.clearSearch();

        assertThat(model.queryProperty().get()).isEmpty();
        assertThat(model.spares()).hasSize(2);
        assertThat(model.emptyProperty().get()).isNull();
    }

    @Test
    void savedSpareIsAnnouncedAndShown() {
        model.load();
        workflow.add.handle(new AddSpare("Смазка", null, null, null, new Money(890_00), 1));

        model.saved();

        assertThat(model.doneKeyProperty().get()).isEqualTo("spares.saved");
        assertThat(model.spares()).hasSize(3);
    }

    private SparesViewModel emptyCatalogue() {
        var nothing = new StockTestWorkflow(session);
        return new SparesViewModel(
                nothing.list, nothing.retire, session, new RolePermissions(), new DirectBackground());
    }

    @Test
    void anEditGivenUpReadsTheListAgainSoTheNextOneStartsFresh() {
        model.load();
        SpareRow seen = model.spares().getFirst();
        model.selectedProperty().set(seen);
        workflow.change.handle(
                new ChangeSpare(seen.id(), seen.version(), seen.name(), null, null, null, new Money(1), null));

        model.changeGivenUp();

        assertThat(model.selectedProperty().get().id()).isEqualTo(seen.id());
        assertThat(model.selectedProperty().get().version()).isEqualTo(seen.version() + 1);
        assertThat(model.doneKeyProperty().get()).isNull();
    }

    @Test
    void nobodySignedInSeesNothing() {
        session.actor = null;

        model.load();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.notSignedIn");
        assertThat(model.spares()).isEmpty();
    }

    // Issue 224: the second error of the same kind in a row was not shown.
    @Test
    void everyFailedReadIsReported() {
        var reported = new ArrayList<String>();
        model.errorKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                reported.add(key);
            }
        });
        session.actor = null;

        model.load();
        model.load();

        assertThat(reported).hasSize(2);
    }

    @Test
    void whatIsNoLongerOfferedIsShownOnRequestAndOfferedAgain() {
        model.load();
        var name = model.spares().getFirst().name();
        int all = model.spares().size();
        model.selectedProperty().set(model.spares().getFirst());

        model.retireOrRestore();

        assertThat(model.doneKeyProperty().get()).isEqualTo("spares.retired");
        assertThat(model.spares()).extracting(SpareRow::name).doesNotContain(name);
        assertThat(model.nothingSelected().get()).isTrue();

        model.withRetiredProperty().set(true);
        assertThat(model.spares()).hasSize(all);
        model.selectedProperty().set(model.spares().getFirst());
        assertThat(model.selectedProperty().get().retired()).isTrue();

        model.retireOrRestore();
        model.withRetiredProperty().set(false);

        assertThat(model.doneKeyProperty().get()).isEqualTo("spares.restored");
        assertThat(model.spares()).hasSize(all);
    }
}

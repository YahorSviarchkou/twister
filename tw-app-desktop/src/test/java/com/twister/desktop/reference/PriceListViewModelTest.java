package com.twister.desktop.reference;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.EmptyList;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.ChangeServiceType;
import com.twister.workflow.reference.PriceListTestWorkflow;
import com.twister.workflow.reference.ServiceTypeRow;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PriceListViewModelTest {

    private static final Actor OWNER = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));
    private static final Actor MECHANIC = new Actor(UserId.newId(), "Pavel", Set.of(Role.MECHANIC));

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final PriceListTestWorkflow workflow = new PriceListTestWorkflow(session);
    private final PriceListViewModel model = new PriceListViewModel(
            workflow.list, workflow.retire, session, new RolePermissions(), new DirectBackground());

    @BeforeEach
    void priceListHasServices() {
        session.actor = OWNER;
        workflow.add.handle(new AddServiceType("Замена цепи", null, new Money(45_000)));
        workflow.add.handle(new AddServiceType("Настройка тормозов", null, new Money(35_000)));
    }

    @Test
    void ownerSeesThePriceListAndMayChangeIt() {
        model.load();

        assertThat(model.services())
                .extracting(ServiceTypeRow::name)
                .containsExactly("Замена цепи", "Настройка тормозов");
        assertThat(model.mayManageProperty().get()).isTrue();
        assertThat(model.nothingSelected().get()).isTrue();
    }

    @Test
    void mechanicOnlyLooksPricesUp() {
        session.actor = MECHANIC;

        model.load();

        assertThat(model.services()).hasSize(2);
        assertThat(model.mayManageProperty().get()).isFalse();
    }

    @Test
    void typingSearchesAndKeepsTheSelectedService() {
        model.load();
        model.selectedProperty().set(model.services().getLast());

        model.queryProperty().set("тормоз");

        assertThat(model.services()).extracting(ServiceTypeRow::name).containsExactly("Настройка тормозов");
        assertThat(model.selectedProperty().get().name()).isEqualTo("Настройка тормозов");

        model.queryProperty().set("цеп");

        assertThat(model.nothingSelected().get()).isTrue();
    }

    @Test
    void anEmptyPriceListOffersTheOwnerTheFirstService() {
        PriceListViewModel empty = emptyPriceList();

        empty.load();

        assertThat(empty.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
        assertThat(empty.mayManageProperty().get()).isTrue();
    }

    @Test
    void mechanicFindsAnEmptyPriceListWithoutTheAddAction() {
        session.actor = MECHANIC;
        PriceListViewModel empty = emptyPriceList();

        empty.load();

        assertThat(empty.emptyProperty().get()).isEqualTo(EmptyList.NOTHING_YET);
        assertThat(empty.mayManageProperty().get()).isFalse();
    }

    @Test
    void aSearchThatMatchesNothingNamesTheTextUntilCleared() {
        model.load();

        assertThat(model.emptyProperty().get()).isNull();

        model.queryProperty().set(" насос ");

        assertThat(model.services()).isEmpty();
        assertThat(model.emptyProperty().get()).isEqualTo(EmptyList.notFound("насос"));

        model.clearSearch();

        assertThat(model.queryProperty().get()).isEmpty();
        assertThat(model.services()).hasSize(2);
        assertThat(model.emptyProperty().get()).isNull();
    }

    @Test
    void savedServiceIsAnnouncedAndShown() {
        model.load();
        workflow.add.handle(new AddServiceType("Диагностика", null, Money.ZERO));

        model.saved();

        assertThat(model.doneKeyProperty().get()).isEqualTo("priceList.saved");
        assertThat(model.services()).hasSize(3);
    }

    @Test
    void anEditGivenUpReadsTheListAgainSoTheNextOneStartsFresh() {
        model.load();
        ServiceTypeRow seen = model.services().getFirst();
        model.selectedProperty().set(seen);
        workflow.change.handle(new ChangeServiceType(seen.id(), seen.version(), seen.name(), null, new Money(1)));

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
        assertThat(model.services()).isEmpty();
    }

    private PriceListViewModel emptyPriceList() {
        var nothing = new PriceListTestWorkflow(session);
        return new PriceListViewModel(
                nothing.list, nothing.retire, session, new RolePermissions(), new DirectBackground());
    }

    // Searches finish in any order; an older answer must not replace a newer one.
    @Test
    void onlyTheLatestSearchIsShown() {
        var later = new HeldBackground();
        var held = new PriceListViewModel(workflow.list, workflow.retire, session, new RolePermissions(), later);

        held.queryProperty().set("цеп");
        held.queryProperty().set("тормоз");
        later.finish(1);
        later.finish(0);

        assertThat(held.services()).extracting(ServiceTypeRow::name).containsExactly("Настройка тормозов");
    }

    /** Runs the work at once but holds the callbacks until the test lets them through. */
    static final class HeldBackground implements Background {

        private final List<Runnable> callbacks = new ArrayList<>();

        @Override
        public <T> void run(
                Supplier<? extends T> work, Consumer<? super T> onDone, Consumer<? super DomainException> onRefused) {
            T result = work.get();
            callbacks.add(() -> onDone.accept(result));
        }

        void finish(int index) {
            callbacks.get(index).run();
        }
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
        var name = model.services().getFirst().name();
        int all = model.services().size();
        model.selectedProperty().set(model.services().getFirst());

        model.retireOrRestore();

        assertThat(model.doneKeyProperty().get()).isEqualTo("priceList.retired");
        assertThat(model.services()).extracting(ServiceTypeRow::name).doesNotContain(name);
        assertThat(model.nothingSelected().get()).isTrue();

        model.withRetiredProperty().set(true);
        assertThat(model.services()).hasSize(all);
        model.selectedProperty().set(model.services().getFirst());
        assertThat(model.selectedProperty().get().retired()).isTrue();

        model.retireOrRestore();
        model.withRetiredProperty().set(false);

        assertThat(model.doneKeyProperty().get()).isEqualTo("priceList.restored");
        assertThat(model.services()).hasSize(all);
    }
}

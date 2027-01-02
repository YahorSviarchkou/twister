package com.twister.desktop.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.desktop.customer.CustomersViewModel.Pager;
import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.desktop.shared.RecordingIntakeStarter;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderId;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.customer.UpdateCustomer;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.vehicle.ChangeVehicle;
import com.twister.workflow.vehicle.ServiceRecord;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javafx.collections.ListChangeListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CustomersViewModelTest {

    private final CustomerCardTestWorkflow workflow = new CustomerCardTestWorkflow();
    private final CustomersViewModel model = model(workflow, new DirectBackground());
    private final RecordingIntakeStarter intakes = new RecordingIntakeStarter();

    private CustomerId anna;
    private CustomerId maria;
    private VehicleId bike;
    private VehicleId scooter;

    @BeforeEach
    void annaHasTwoVehiclesAndOrders() {
        workflow.orders.session.switchTo(SwitchableActor.FRONT_DESK);
        anna = workflow.customer("Petrova", "Anna", "+375291234567");
        bike = workflow.vehicle(anna, "Merida Big.Nine");
        scooter = workflow.vehicle(anna, "Xiaomi 4 Pro");
        workflow.orders.clock.advance(Duration.ofMinutes(1));
        maria = workflow.customer("Orlova", "Maria", "+375447778899");
        workflow.orders.clock.advance(Duration.ofMinutes(1));
    }

    @Test
    void screenOpensWithEveryCustomerTheMostRecentFirst() {
        model.shown();

        assertThat(model.customers()).extracting(CustomerMatch::id).containsExactly(maria, anna);
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 2, 2));
        assertThat(model.pagerProperty().get().hasPrevious()).isFalse();
        assertThat(model.pagerProperty().get().hasNext()).isFalse();
        assertThat(model.emptyKeyProperty().get()).isEqualTo("customers.empty.none");

        workflow.order(anna, bike, "Brakes squeal");
        model.shown();

        assertThat(model.customers()).extracting(CustomerMatch::id).containsExactly(anna, maria);
    }

    @Test
    void pagerMovesThroughEveryCustomerAndStopsAtTheEnds() {
        List<CustomerId> newestFirst = new ArrayList<>(List.of(maria, anna));
        for (int i = 0; i < 2 * CustomersViewModel.LIMIT - 1; i++) {
            newestFirst.addFirst(workflow.customer("Customer " + i, "Anna", null));
            workflow.orders.clock.advance(Duration.ofMinutes(1));
        }
        model.shown();

        model.previousPage();

        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 50, 101));
        assertThat(ids()).isEqualTo(newestFirst.subList(0, 50));

        model.nextPage();

        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(51, 100, 101));
        assertThat(model.pagerProperty().get().hasPrevious()).isTrue();
        assertThat(model.pagerProperty().get().hasNext()).isTrue();
        assertThat(ids()).isEqualTo(newestFirst.subList(50, 100));

        model.nextPage();
        model.nextPage();

        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(101, 101, 101));
        assertThat(model.pagerProperty().get().page()).isEqualTo(3);
        assertThat(model.pagerProperty().get().pages()).isEqualTo(3);
        model.openPage(1);
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 50, 101));
        model.openPage(4);
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 50, 101));
        model.openPage(3);
        assertThat(model.pagerProperty().get().hasNext()).isFalse();
        assertThat(ids()).containsExactly(anna);

        model.previousPage();

        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(51, 100, 101));
    }

    @Test
    void searchHidesThePagerAndClearingItStartsAgainAtTheFirstPage() {
        for (int i = 0; i < CustomersViewModel.LIMIT; i++) {
            workflow.customer("Customer " + i, "Anna", null);
        }
        model.shown();
        model.nextPage();
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(51, 52, 52));

        model.search("petrova");

        assertThat(ids()).containsExactly(anna);
        assertThat(model.pagerProperty().get()).isNull();

        model.nextPage();

        assertThat(ids()).containsExactly(anna);

        model.search(" ");

        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 50, 52));
        assertThat(model.customers()).hasSize(CustomersViewModel.LIMIT);
    }

    @Test
    void emptyListSaysWhetherNobodyIsRegisteredOrNobodyIsFound() {
        var empty = new CustomerCardTestWorkflow();
        var nobody = model(empty, new DirectBackground());

        assertThat(nobody.emptyKeyProperty().get()).isNull();

        nobody.shown();

        assertThat(nobody.customers()).isEmpty();
        assertThat(nobody.pagerProperty().get()).isNull();
        assertThat(nobody.emptyKeyProperty().get()).isEqualTo("customers.empty.none");

        model.shown();
        model.search("Sidorov");

        assertThat(model.customers()).isEmpty();
        assertThat(model.emptyKeyProperty().get()).isEqualTo("customers.empty.notFound");
    }

    @Test
    void anAnswerToAnOlderListIsDropped() {
        var background = new HeldBackground();
        var held = model(workflow, background);
        held.shown();
        held.search("Petrova");

        background.finishLast();
        background.finishAll();

        assertThat(held.customers()).extracting(CustomerMatch::id).containsExactly(anna);
        assertThat(held.pagerProperty().get()).isNull();
        assertThat(held.emptyKeyProperty().get()).isEqualTo("customers.empty.notFound");
    }

    @Test
    void pageKeepsTheCustomerPickedWhileItHasThem() {
        model.shown();
        model.selectedProperty().set(model.customers().getLast());
        CustomerId ivan = workflow.customer("Ivanov", "Ivan", null);

        model.shown();

        assertThat(ids()).containsExactly(ivan, maria, anna);
        assertThat(model.selectedProperty().get().id()).isEqualTo(anna);
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 3, 3));
    }

    @Test
    void cardOpensOnAClickOnly() {
        model.shown();

        assertThat(model.cardOpenProperty().get()).isFalse();

        model.openCard();

        assertThat(model.cardOpenProperty().get()).isFalse();

        model.selectedProperty().set(model.customers().getFirst());
        model.selectedProperty().set(model.customers().getLast());

        assertThat(model.cardOpenProperty().get()).isFalse();
        assertThat(model.vehicles()).hasSize(2);

        model.openCard();

        assertThat(model.cardOpenProperty().get()).isTrue();

        model.selectedProperty().set(model.customers().getFirst());

        assertThat(model.cardOpenProperty().get()).isTrue();
        assertThat(model.vehicles()).isEmpty();
    }

    @Test
    void closingTheCardLetsTheCustomerGoAndDropsTheirPendingReads() {
        workflow.order(anna, bike, "Brakes squeal");
        var background = new HeldBackground();
        var held = model(workflow, background);
        held.search("Petrova");
        background.finishAll();
        held.selectedProperty().set(held.customers().getFirst());
        held.openCard();

        held.closeCard();
        background.finishAll();

        assertThat(held.cardOpenProperty().get()).isFalse();
        assertThat(held.selectedProperty().get()).isNull();
        assertThat(held.orders()).isEmpty();
        assertThat(held.serviceBook()).isEmpty();
    }

    @Test
    void storedCustomerAndAddedVehicleOpenTheCard() {
        model.shown();
        CustomerId ivan = workflow.customer("Ivanov", "Ivan", null);

        model.customerSaved(ivan);

        assertThat(model.cardOpenProperty().get()).isTrue();

        model.selectedProperty().set(byId(anna));
        model.closeCard();
        model.selectedProperty().set(byId(anna));
        model.vehicleAdded(workflow.vehicle(anna, "Micro Speed"));

        assertThat(model.cardOpenProperty().get()).isTrue();
        assertThat(model.selectedProperty().get().id()).isEqualTo(anna);
    }

    @Test
    void cardStaysOpenWhileTheListHasTheCustomerAndClosesWithoutThem() {
        model.shown();
        // As the table does, which drops its selection while its rows are replaced.
        model.customers().addListener((ListChangeListener<CustomerMatch>)
                change -> model.selectedProperty().set(null));
        model.selectedProperty().set(byId(anna));
        model.openCard();

        model.shown();

        assertThat(model.selectedProperty().get().id()).isEqualTo(anna);
        assertThat(model.cardOpenProperty().get()).isTrue();

        model.search("Orlova");

        assertThat(model.selectedProperty().get()).isNull();
        assertThat(model.cardOpenProperty().get()).isFalse();
    }

    @Test
    void pickingACustomerShowsTheirVehiclesOrdersAndTheFirstVehiclesBook() {
        OrderId bikeOrder = workflow.order(anna, bike, "Brakes squeal");
        workflow.orders.clock.advance(Duration.ofDays(1));
        OrderId scooterOrder = workflow.order(anna, scooter, "Flat tyre");
        workflow.orders.cancel(scooterOrder, "Fixed it himself");
        model.shown();

        model.search("petrova");
        model.selectedProperty().set(model.customers().getFirst());

        assertThat(model.customers()).extracting(CustomerMatch::fullName).containsExactly("Petrova Anna");
        assertThat(model.vehicles()).extracting(OwnedVehicle::id).containsExactlyInAnyOrder(bike, scooter);
        assertThat(model.orders())
                .extracting(BoardRow::id, BoardRow::subjectName)
                .containsExactly(tuple(scooterOrder, "Xiaomi 4 Pro"), tuple(bikeOrder, "Merida Big.Nine"));
        OwnedVehicle first = model.selectedVehicleProperty().get();
        assertThat(first).isEqualTo(model.vehicles().getFirst());
        assertThat(model.serviceBook())
                .extracting(ServiceRecord::order)
                .containsExactly(first.id().equals(bike) ? bikeOrder : scooterOrder);

        model.selectedVehicleProperty().set(vehicle(first.id().equals(bike) ? scooter : bike));

        assertThat(model.serviceBook())
                .extracting(ServiceRecord::order)
                .containsExactly(first.id().equals(bike) ? scooterOrder : bikeOrder);
    }

    @Test
    void totalIsWhatTheOrdersCharge() {
        workflow.orders.session.switchTo(SwitchableActor.OWNER);
        OrderId estimated = workflow.order(anna, bike, "Brakes squeal");
        workflow.orders.startDiagnosis.handle(new StartDiagnosis(estimated));
        workflow.orders.recordDiagnosis.handle(new RecordDiagnosis(estimated, 0, "Worn pads", Money.ZERO));
        workflow.orders.addItem(estimated, 2_500);
        OrderId cancelled = workflow.order(anna, bike, "Gears skip");
        workflow.orders.startDiagnosis.handle(new StartDiagnosis(cancelled));
        workflow.orders.recordDiagnosis.handle(new RecordDiagnosis(cancelled, 0, "Worn cable", new Money(300)));
        workflow.orders.addItem(cancelled, 900);
        workflow.orders.cancel(cancelled, "Too expensive");

        pickAnna();

        // The cancelled order charges its diagnosis, not the work that was not done.
        assertThat(model.ordersTotalProperty().get()).isEqualTo(new Money(2_800));

        model.selectedProperty().set(null);

        assertThat(model.orders()).isEmpty();
        assertThat(model.ordersTotalProperty().get()).isNull();
        assertThat(model.vehicles()).isEmpty();
        assertThat(model.serviceBook()).isEmpty();
    }

    @Test
    void searchKeepsTheCustomerPickedWhileItFindsThem() {
        pickAnna();

        model.search("+375 29");

        assertThat(model.selectedProperty().get().id()).isEqualTo(anna);

        model.search("Orlova");

        assertThat(model.customers()).extracting(CustomerMatch::fullName).containsExactly("Orlova Maria");
        assertThat(model.selectedProperty().get()).isNull();

        model.search("  ");

        assertThat(model.customers()).extracting(CustomerMatch::id).containsExactly(maria, anna);
        assertThat(model.selectedProperty().get()).isNull();
    }

    @Test
    void newCustomerComesFirstAndIsPicked() {
        model.search("Petrova");
        CustomerId ivan = workflow.customer("Ivanov", "Ivan", null);

        model.customerSaved(ivan);

        assertThat(model.doneKeyProperty().get()).isEqualTo("customers.saved");
        assertThat(model.customers()).extracting(CustomerMatch::id).containsExactly(ivan, anna);
        assertThat(model.selectedProperty().get().id()).isEqualTo(ivan);
        assertThat(model.vehicles()).isEmpty();
        assertThat(model.selectedVehicleProperty().get()).isNull();
    }

    @Test
    void changedCustomerIsShownInPlaceWithTheSameVehiclePicked() {
        pickAnna();
        model.selectedVehicleProperty().set(vehicle(scooter));
        workflow.update.handle(new UpdateCustomer(anna, 0, "Petrova", "Anna", "Sergeevna", "+375291234567", null));

        model.customerSaved(anna);

        assertThat(model.customers()).hasSize(1);
        assertThat(model.selectedProperty().get().fullName()).isEqualTo("Petrova Anna Sergeevna");
        assertThat(model.selectedVehicleProperty().get().id()).isEqualTo(scooter);
    }

    @Test
    void addedVehicleIsPicked() {
        pickAnna();
        VehicleId kick = workflow.vehicle(anna, "Micro Speed");

        model.vehicleAdded(kick);

        assertThat(model.doneKeyProperty().get()).isEqualTo("customers.vehicle.added");
        assertThat(model.vehicles()).hasSize(3);
        assertThat(model.selectedVehicleProperty().get().id()).isEqualTo(kick);
        assertThat(model.serviceBook()).isEmpty();
    }

    @Test
    void aVehicleChangedOrGivenUpIsShownAsStored() {
        pickAnna();
        model.selectedVehicleProperty().set(vehicle(scooter));
        workflow.changeVehicle.handle(
                new ChangeVehicle(scooter, 0, "Red scooter", null, null, null, null, null, null, null));

        model.changeGivenUp();

        assertThat(model.doneKeyProperty().get()).isNull();
        assertThat(model.selectedVehicleProperty().get().id()).isEqualTo(scooter);
        assertThat(model.selectedVehicleProperty().get().version())
                .as("the next try starts from the stored one")
                .isEqualTo(1);

        model.vehicleChanged(scooter);

        assertThat(model.doneKeyProperty().get()).isEqualTo("customers.vehicle.saved");
        assertThat(model.selectedVehicleProperty().get().name()).isEqualTo("Red scooter");
    }

    @Test
    void cardReadsItsOrdersAgainWhenOrdersChangeAndWhenShownAgain() {
        model.shown();
        pickAnna();
        OrderId first = workflow.order(anna, bike, "Brakes squeal");

        model.ordersChanged(Set.of(first));

        assertThat(model.orders()).extracting(BoardRow::id).containsExactly(first);

        OrderId second = workflow.order(anna, bike, "Gears skip");
        model.shown();

        assertThat(model.orders()).extracting(BoardRow::id).containsExactly(second, first);
    }

    @Test
    void frontDeskStartsAnOrderForTheCustomerAndVehiclePicked() {
        model.setIntakeStarter(intakes);
        model.shown();
        model.search("Petrova");

        model.startOrder();

        assertThat(intakes.started).isEmpty();

        model.selectedProperty().set(model.customers().getFirst());
        model.selectedVehicleProperty().set(vehicle(scooter));
        model.startOrder();
        model.selectedVehicleProperty().set(null);
        model.startOrder();

        assertThat(model.mayManageProperty().get()).isTrue();
        assertThat(model.mayStartOrderProperty().get()).isTrue();
        assertThat(intakes.started).containsExactly(anna + " " + scooter, anna + " null");
    }

    @Test
    void mechanicOnlyLooks() {
        model.setIntakeStarter(intakes);
        workflow.orders.session.switchTo(SwitchableActor.MECHANIC);
        model.shown();
        pickAnna();

        model.startOrder();

        assertThat(model.mayManageProperty().get()).isFalse();
        assertThat(model.mayStartOrderProperty().get()).isFalse();
        assertThat(intakes.started).isEmpty();
        assertThat(model.vehicles()).hasSize(2);
    }

    @Test
    void withoutAnIntakeNobodyStartsOrdersHere() {
        model.shown();

        assertThat(model.mayStartOrderProperty().get()).isFalse();
    }

    @Test
    void ordersOpenThroughTheOpener() {
        List<OrderId> opened = new ArrayList<>();
        model.setOpener(opened::add);
        OrderId order = workflow.order(anna, bike, "Brakes squeal");

        model.openOrder(order);
        model.openOrder(null);

        assertThat(opened).containsExactly(order);
    }

    @Test
    void unknownCustomerIsReported() {
        model.customerSaved(CustomerId.newId());

        assertThat(model.errorKeyProperty().get()).isEqualTo("customer.notFound");
    }

    private static CustomersViewModel model(CustomerCardTestWorkflow workflow, Background background) {
        return new CustomersViewModel(
                workflow.find,
                workflow.list,
                workflow.show,
                workflow.customerOrders,
                workflow.serviceBook,
                workflow.orders.access,
                workflow.orders.session,
                background);
    }

    private List<CustomerId> ids() {
        return model.customers().stream().map(CustomerMatch::id).toList();
    }

    private CustomerMatch byId(CustomerId id) {
        return model.customers().stream()
                .filter(customer -> customer.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    private void pickAnna() {
        model.search("Petrova");
        model.selectedProperty().set(model.customers().getFirst());
    }

    private OwnedVehicle vehicle(VehicleId id) {
        return model.vehicles().stream()
                .filter(vehicle -> vehicle.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void aStoredCustomerDoesNotTakeOverFromTheOnePickedMeanwhile() {
        var background = new HeldBackground();
        var held = model(workflow, background);
        held.shown();
        background.finishAll();
        held.selectedProperty().set(held.customers().getFirst());
        background.finishAll();
        CustomerId first = held.customers().getFirst().id();
        CustomerMatch other = held.customers().getLast();

        held.customerSaved(first);
        held.selectedProperty().set(other);
        background.finishAll();

        assertThat(held.selectedProperty().get().id()).isEqualTo(other.id());
    }

    // Issue 224: the orders, the total and the service book of the customer before stayed until the read ended.
    @Test
    void nothingOfThePreviousCustomerStaysWhileTheNextIsRead() {
        workflow.order(anna, bike, "Brakes squeal");
        var background = new HeldBackground();
        var held = model(workflow, background);
        held.shown();
        background.finishAll();
        held.selectedProperty()
                .set(held.customers().stream()
                        .filter(customer -> customer.id().equals(anna))
                        .findFirst()
                        .orElseThrow());
        background.finishAll();
        assertThat(held.orders()).hasSize(1);

        held.ordersChanged(Set.of());
        assertThat(held.orders()).as("the same customer read again").hasSize(1);
        held.selectedProperty()
                .set(held.customers().stream()
                        .filter(customer -> customer.id().equals(maria))
                        .findFirst()
                        .orElseThrow());

        assertThat(held.orders()).isEmpty();
        assertThat(held.ordersTotalProperty().get()).isNull();
        assertThat(held.serviceBook()).isEmpty();
    }

    @Test
    void aNewCustomerIsCountedByThePages() {
        for (int i = 0; i < 48; i++) {
            workflow.customer("Surname" + i, "Name", null);
        }
        model.shown();
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 50, 50));

        model.customerSaved(workflow.customer("Ivanov", "Ivan", null));
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 50, 51));
        assertThat(model.pagerProperty().get().pages()).isEqualTo(2);

        // A change of a customer in the list adds nobody.
        model.customerSaved(anna);
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(1, 50, 51));
        model.openPage(2);
        assertThat(model.pagerProperty().get()).isEqualTo(new Pager(51, 51, 51));
    }
}

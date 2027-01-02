package com.twister.desktop.intake;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DeferredBackground;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.customer.ShowCustomer;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.vehicle.AddVehicleBrand;
import com.twister.workflow.vehicle.InMemoryVehicleTypes;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The intake screen over the real customer, vehicle and order use cases on in-memory ports. */
class IntakeViewModelTest {

    private final CustomerCardTestWorkflow people = new CustomerCardTestWorkflow();
    private final TestWorkflow orders = people.orders;
    private final IntakeViewModel model = modelOn(new DirectBackground());

    private CustomerId ivanova;
    private VehicleId blueCube;

    @BeforeEach
    void frontDeskWithARegularCustomer() {
        orders.session.switchTo(SwitchableActor.FRONT_DESK);
        ivanova = people.customer("Ivanova", "Anna", "+375291234567");
        long merida =
                people.addVehicleBrand.handle(new AddVehicleBrand("Merida")).id();
        blueCube = people.registerVehicle.handle(new RegisterVehicle(
                ivanova, "Blue Cube", null, "Aim", 2022, InMemoryVehicleTypes.BIKE, merida, null, null));
        model.load();
    }

    @Test
    void findsTheCustomerByPhoneDigitsWithVehiclesAndVisits() {
        people.order(ivanova, blueCube, "Puncture");

        search("29 123");

        assertThat(model.matches()).singleElement().satisfies(match -> {
            assertThat(match.fullName()).isEqualTo("Ivanova Anna");
            assertThat(match.vehicles())
                    .extracting(CustomerMatch.OwnedVehicle::name)
                    .containsExactly("Blue Cube");
            assertThat(match.orderCount()).isEqualTo(1);
            assertThat(model.lastVisitDay(match)).isEqualTo(TestWorkflow.TODAY);
        });
        assertThat(model.nobodyFoundProperty().get()).isFalse();
    }

    @Test
    void findsNobodyAndClearsTheListForABlankQuery() {
        search("Sidorov");

        assertThat(model.matches()).isEmpty();
        assertThat(model.nobodyFoundProperty().get()).isTrue();

        search("anna");
        search(" ");

        assertThat(model.matches()).isEmpty();
        assertThat(model.nobodyFoundProperty().get()).isFalse();
    }

    @Test
    void startsForACustomerAndVehiclePickedElsewhere() {
        VehicleId redMerida = people.vehicle(ivanova, "Red Merida");

        model.startFor(ivanova, redMerida);

        assertThat(model.customerProperty().get().id()).isEqualTo(ivanova);
        assertThat(model.vehicles()).hasSize(2);
        assertThat(model.vehicleProperty().get().id()).isEqualTo(redMerida);

        model.startFor(ivanova, null);

        assertThat(model.vehicleProperty().get()).isNull();
    }

    @Test
    void choosingACustomerPicksTheirOnlyVehicle() {
        search("Ivanova");

        model.choose(model.matches().getFirst());

        assertThat(model.customerProperty().get().id()).isEqualTo(ivanova);
        assertThat(model.vehicleProperty().get().id()).isEqualTo(blueCube);

        model.changeCustomer();

        assertThat(model.customerProperty().get()).isNull();
        assertThat(model.vehicles()).isEmpty();
        assertThat(model.vehicleProperty().get()).isNull();
    }

    @Test
    void onlyTypedInputIsWorthAQuestionBeforeLeaving() {
        chooseIvanova();
        assertThat(model.hasUnsavedInput()).as("a customer picked").isFalse();

        model.complaintProperty().set("Puncture");
        assertThat(model.hasUnsavedInput()).isTrue();
        model.complaintProperty().set(" ");
        assertThat(model.hasUnsavedInput()).isFalse();

        model.openNewVehicle();
        assertThat(model.hasUnsavedInput()).as("an empty form").isFalse();
        model.newVehicle().nameProperty().set("Blue Cube");
        assertThat(model.hasUnsavedInput()).isTrue();
        model.newVehicle().nameProperty().set("");
        model.newVehicle().typeAndBrand().brandNameProperty().set("Cube");
        assertThat(model.hasUnsavedInput()).as("a brand typed").isTrue();
        model.newVehicle().typeAndBrand().brandNameProperty().set("");
        model.newVehicle()
                .typeAndBrand()
                .typeProperty()
                .set(model.newVehicle().typeAndBrand().types().getFirst());
        assertThat(model.hasUnsavedInput()).as("a type picked").isTrue();
        model.newVehicle().cancel();

        model.openNewCustomer();
        model.newCustomer().nameProperty().set("Anna");
        assertThat(model.hasUnsavedInput()).isTrue();

        model.newIntake();
        assertThat(model.hasUnsavedInput()).isFalse();
    }

    @Test
    void registersANewCustomerFromTheTypedPhone() {
        search("+375 33 765-43-21");
        model.openNewCustomer();
        var form = model.newCustomer();
        assertThat(form.phoneProperty().get()).isEqualTo("+375 33 765-43-21");
        form.surnameProperty().set("Kravtsov");
        form.nameProperty().set("Denis");

        model.saveNewCustomer();

        CustomerMatch chosen = model.customerProperty().get();
        assertThat(chosen.fullName()).isEqualTo("Kravtsov Denis");
        assertThat(chosen.phone()).isEqualTo("+375337654321");
        assertThat(chosen.vehicles()).isEmpty();
        assertThat(orders.customers.findById(chosen.id())).isPresent();
        assertThat(form.openProperty().get()).isFalse();
        assertThat(model.vehicleProperty().get()).isNull();
    }

    @Test
    void theNewCustomerFormListsItsBlankRequiredFields() {
        model.openNewCustomer();
        var form = model.newCustomer();

        assertThat(form.missingFieldsProperty().getValue())
                .containsExactly("intake.customer.surname", "intake.customer.name", "intake.customer.phone");

        form.surnameProperty().set("Kravtsov");
        form.nameProperty().set("  ");
        form.emailProperty().set("denis@example.com");

        assertThat(form.missingFieldsProperty().getValue())
                .containsExactly("intake.customer.name", "intake.customer.phone");

        form.nameProperty().set("Denis");
        form.phoneProperty().set("+375 33 765-43-21");

        assertThat(form.missingFieldsProperty().getValue()).isEmpty();
    }

    @Test
    void aNewCustomerOpenedFromATypedPhoneStillNeedsTheNames() {
        search("+375 33 765-43-21");
        model.openNewCustomer();

        assertThat(model.newCustomer().missingFieldsProperty().getValue())
                .containsExactly("intake.customer.surname", "intake.customer.name");
    }

    @Test
    void newCustomerProblemsPointAtTheirField() {
        model.openNewCustomer();
        var form = model.newCustomer();
        form.surnameProperty().set("Kravtsov");

        model.saveNewCustomer();

        assertThat(form.errorKeyProperty().get()).isEqualTo("intake.customer.phone.missing");
        assertThat(NewCustomerForm.fieldOf(form.errorKeyProperty().get())).isEqualTo("phone");

        form.phoneProperty().set("+375 29 123-45-67");
        model.saveNewCustomer();

        assertThat(form.errorKeyProperty().get()).isEqualTo("customer.name.missing");
        assertThat(NewCustomerForm.fieldOf(form.errorKeyProperty().get())).isEqualTo("name");

        form.nameProperty().set("Denis");
        model.saveNewCustomer();

        assertThat(form.errorKeyProperty().get()).isEqualTo("customer.phone.taken");
        assertThat(model.customerProperty().get()).isNull();
        assertThat(orders.customers.count()).isEqualTo(1);
    }

    @Test
    void addsAVehicleToTheChosenCustomerAndPicksIt() {
        chooseIvanova();
        model.openNewVehicle();
        var form = model.newVehicle();
        var fields = form.typeAndBrand();
        assertThat(fields.types())
                .extracting(VehicleTypeChoice::code)
                .containsExactly("BIKE", "KICK_SCOOTER", "E_SCOOTER");
        assertThat(fields.brandNames()).containsExactly("Merida");
        form.nameProperty().set("Red Merida");
        fields.typeProperty().set(fields.types().getFirst());
        fields.brandNameProperty().set("merida");
        form.modelProperty().set("Big.Nine 300");
        form.yearProperty().set("2021");

        model.saveNewVehicle();

        var added = model.vehicleProperty().get();
        assertThat(added.name()).isEqualTo("Red Merida");
        assertThat(added.type()).isEqualTo("BIKE");
        assertThat(added.brand()).isEqualTo("Merida");
        assertThat(model.vehicles()).hasSize(2).contains(added);
        var stored = people.vehicles.findById(added.id()).orElseThrow();
        assertThat(stored.owner()).isEqualTo(ivanova);
        assertThat(stored.issueYear()).isEqualTo(2021);
        assertThat(form.openProperty().get()).isFalse();
        assertThat(fields.typeProperty().get()).isNull();
        assertThat(fields.brandNameProperty().get()).isEmpty();
        assertThat(people.vehicleBrands.count()).isOne();
    }

    @Test
    void theNewVehicleFormNeedsTheTypeAndTheName() {
        chooseIvanova();
        model.openNewVehicle();
        var form = model.newVehicle();

        assertThat(form.missingFieldsProperty().getValue())
                .containsExactly("intake.vehicle.type", "intake.required.vehicleName");

        form.typeAndBrand().typeProperty().set(new VehicleTypeChoice(1, "BIKE"));
        form.nameProperty().set(" ");
        form.yearProperty().set("2021");

        assertThat(form.missingFieldsProperty().getValue()).containsExactly("intake.required.vehicleName");

        form.nameProperty().set("Red Merida");

        assertThat(form.missingFieldsProperty().getValue()).isEmpty();
    }

    @Test
    void addsABrandTypedForANewVehicleAndOffersItNextTime() {
        chooseIvanova();
        model.openNewVehicle();
        var form = model.newVehicle();
        form.nameProperty().set("Grey Kugoo");
        form.typeAndBrand().typeProperty().set(form.typeAndBrand().types().getLast());
        form.typeAndBrand().brandNameProperty().set(" Kugoo ");

        model.saveNewVehicle();

        var added = model.vehicleProperty().get();
        assertThat(added.type()).isEqualTo("E_SCOOTER");
        assertThat(added.brand()).isEqualTo("Kugoo");
        assertThat(people.vehicles.findById(added.id()).orElseThrow().brand().getName())
                .isEqualTo("Kugoo");
        assertThat(form.typeAndBrand().brandNames()).containsExactly("Kugoo", "Merida");
    }

    @Test
    void refusesAVehicleWithoutNameOrWithAnImpossibleYear() {
        chooseIvanova();
        model.openNewVehicle();
        var form = model.newVehicle();
        form.yearProperty().set("21");

        model.saveNewVehicle();

        assertThat(form.errorKeyProperty().get()).isEqualTo("vehicle.year.invalid");

        form.yearProperty().set("");
        model.saveNewVehicle();

        assertThat(form.errorKeyProperty().get()).isEqualTo("vehicle.name.missing");

        form.nameProperty().set("Red Cube");
        form.colourProperty().set("r".repeat(61));
        model.saveNewVehicle();

        assertThat(form.errorKeyProperty().get()).isEqualTo("vehicle.colour.tooLong");
        assertThat(form.colourProperty().get()).as("what was typed stays").hasSize(61);
        assertThat(people.vehicles.count()).isEqualTo(1);
        assertThat(model.vehicleProperty().get().id()).isEqualTo(blueCube);
    }

    @Test
    void aVehicleRegisteredNowIsThereWhenTheSameCustomerIsChosenAgain() {
        model.queryProperty().set("Ivanova");
        model.search();
        model.chooseMatch(model.matches().getFirst());
        model.openNewVehicle();
        model.newVehicle().nameProperty().set("Red Cube");
        model.saveNewVehicle();

        model.changeCustomer();
        model.chooseMatch(model.matches().getFirst());

        assertThat(model.vehicles()).extracting(OwnedVehicle::name).containsExactly("Blue Cube", "Red Cube");
    }

    @Test
    void aNameTheCustomerAlreadyHasWarnsAndCanBeKept() {
        chooseIvanova();
        model.openNewVehicle();
        var form = model.newVehicle();
        form.nameProperty().set("blue cube");

        assertThat(form.nameRepeatedProperty().get()).isTrue();

        form.serialNumberProperty().set(" WTU 123-A ");
        form.colourProperty().set("blue");
        assertThat(form.hasInput()).isTrue();
        model.saveNewVehicle();

        OwnedVehicle added = model.vehicleProperty().get();
        assertThat(added.id()).isNotEqualTo(blueCube);
        assertThat(added.serialNumber()).isEqualTo("WTU 123-A");
        assertThat(added.colour()).isEqualTo("blue");
        assertThat(form.serialNumberProperty().get()).isEmpty();
        assertThat(form.nameRepeatedProperty().get()).isFalse();
    }

    @Test
    void theVehicleChosenBeforeDoesNotCountWhileANewOneIsTypedIn() {
        chooseIvanova();
        model.complaintProperty().set("Brakes squeal");
        model.dueInDays(4);
        model.openNewVehicle();
        model.newVehicle().nameProperty().set("Red Merida");

        assertThat(model.canAccept().get()).isFalse();
        assertThat(model.missingFieldsProperty().getValue()).containsExactly("intake.required.vehicle");
        model.accept();
        assertThat(orders.orders.all()).isEmpty();

        model.newVehicle().cancel();
        assertThat(model.vehicleProperty().get().id()).isEqualTo(blueCube);
        assertThat(model.canAccept().get()).isTrue();

        model.openNewVehicle();
        model.newVehicle().nameProperty().set("Red Merida");
        model.saveNewVehicle();
        model.accept();

        assertThat(orders.stored(model.acceptedProperty().get().id()).subjectId())
                .isEqualTo(model.vehicleProperty().get().id().asSubject())
                .isNotEqualTo(blueCube.asSubject());
    }

    @Test
    void aVehicleRegisteredLateIsNotGivenToTheNextCustomer() {
        CustomerId smirnov = people.customer("Smirnov", "Oleg", "+375337654321");
        var answers = new DeferredBackground();
        var slow = modelOn(answers);
        slow.choose(match(ivanova));
        slow.openNewVehicle();
        slow.newVehicle().nameProperty().set("Red Merida");
        slow.saveNewVehicle();

        slow.changeCustomer();
        slow.choose(match(smirnov));
        slow.openNewVehicle();
        slow.newVehicle().nameProperty().set("Grey Kugoo");
        answers.deliverAll();

        assertThat(slow.vehicles()).isEmpty();
        assertThat(slow.vehicleProperty().get()).isNull();
        // What is typed for the next customer stays.
        assertThat(slow.newVehicle().openProperty().get()).isTrue();
        assertThat(slow.newVehicle().nameProperty().get()).isEqualTo("Grey Kugoo");
    }

    @Test
    void aVehicleRegisteredAfterItsFormWasCancelledIsOfferedButNotChosen() {
        var answers = new DeferredBackground();
        var slow = modelOn(answers);
        slow.choose(match(ivanova));
        slow.openNewVehicle();
        slow.newVehicle().nameProperty().set("Red Merida");
        slow.saveNewVehicle();

        slow.newVehicle().cancel();
        answers.deliverAll();

        assertThat(slow.vehicles())
                .extracting(CustomerMatch.OwnedVehicle::name)
                .containsExactly("Blue Cube", "Red Merida");
        assertThat(slow.vehicleProperty().get().id()).isEqualTo(blueCube);
    }

    @Test
    void aLateVehicleIsNotChosenBehindTheNextNewVehicleForm() {
        var answers = new DeferredBackground();
        var slow = modelOn(answers);
        slow.choose(match(ivanova));
        slow.openNewVehicle();
        slow.newVehicle().nameProperty().set("Red Merida");
        slow.saveNewVehicle();
        slow.newVehicle().cancel();
        slow.openNewVehicle();
        slow.newVehicle().nameProperty().set("Grey Kugoo");

        answers.deliverAll();

        assertThat(slow.vehicleProperty().get().id()).isEqualTo(blueCube);
        assertThat(slow.vehicles()).hasSize(2);
        assertThat(slow.newVehicle().nameProperty().get()).isEqualTo("Grey Kugoo");
    }

    @Test
    void shortcutsPromiseDaysFromTheWorkshopsToday() {
        assertThat(model.today()).isEqualTo(TestWorkflow.TODAY);

        model.dueInDays(2);
        assertThat(model.dueDateProperty().get()).isEqualTo(TestWorkflow.TODAY.plusDays(2));

        model.dueInDays(7);
        assertThat(model.dueDateProperty().get()).isEqualTo(TestWorkflow.TODAY.plusDays(7));
    }

    @Test
    void acceptsTheOrderOnceEverythingIsGiven() {
        chooseIvanova();
        assertThat(model.canAccept().get()).isFalse();
        model.complaintProperty().set("  Brakes squeal  ");
        model.conditionProperty().set("Scratched frame ");
        assertThat(model.canAccept().get()).isFalse();
        model.dueInDays(4);
        assertThat(model.canAccept().get()).isTrue();

        model.accept();

        var accepted = model.acceptedProperty().get();
        assertThat(accepted.number()).isEqualTo(new OrderNumber(2026, 1));
        RepairOrder stored = orders.stored(accepted.id());
        assertThat(stored.customerId()).isEqualTo(ivanova);
        assertThat(stored.subjectId()).isEqualTo(blueCube.asSubject());
        assertThat(stored.complaint()).isEqualTo("Brakes squeal");
        assertThat(stored.intake()).isEqualTo(new IntakeNotes("Scratched frame", null));
        assertThat(stored.dueDate()).isEqualTo(TestWorkflow.TODAY.plusDays(4));
        assertThat(model.canAccept().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isNull();
    }

    @Test
    void listsWhatAcceptingStillNeedsInTheOrderOfTheForm() {
        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly(
                        "intake.required.customer",
                        "intake.required.vehicle",
                        "intake.required.complaint",
                        "intake.required.due");

        chooseIvanova();

        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly("intake.required.complaint", "intake.required.due");

        model.dueInDays(2);

        assertThat(model.missingFieldsProperty().getValue()).containsExactly("intake.required.complaint");
        assertThat(model.canAccept().get()).isFalse();

        model.complaintProperty().set("Brakes squeal");

        assertThat(model.missingFieldsProperty().getValue()).isEmpty();
        assertThat(model.canAccept().get()).isTrue();

        model.changeCustomer();

        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly("intake.required.customer", "intake.required.vehicle");
        assertThat(model.canAccept().get()).isFalse();
    }

    @Test
    void anAcceptedOrderListsNothingMissing() {
        chooseIvanova();
        model.complaintProperty().set("Brakes squeal");
        model.dueInDays(4);

        model.accept();

        assertThat(model.acceptedProperty().get()).isNotNull();
        assertThat(model.missingFieldsProperty().getValue()).isEmpty();
        assertThat(model.canAccept().get()).isFalse();

        model.newIntake();

        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly(
                        "intake.required.customer",
                        "intake.required.vehicle",
                        "intake.required.complaint",
                        "intake.required.due");
    }

    @Test
    void nextIntakeStartsEmpty() {
        chooseIvanova();
        model.complaintProperty().set("Brakes squeal");
        model.conditionProperty().set("Scratched frame");
        model.itemsLeftProperty().set("Charger");
        model.dueInDays(4);
        model.accept();

        model.newIntake();

        assertThat(model.acceptedProperty().get()).isNull();
        assertThat(model.queryProperty().get()).isEmpty();
        assertThat(model.matches()).isEmpty();
        assertThat(model.customerProperty().get()).isNull();
        assertThat(model.vehicleProperty().get()).isNull();
        assertThat(model.complaintProperty().get()).isEmpty();
        assertThat(model.conditionProperty().get()).isEmpty();
        assertThat(model.itemsLeftProperty().get()).isEmpty();
        assertThat(model.dueDateProperty().get()).isNull();
    }

    @Test
    void theNewOrderKeysKeepAnIntakeBeingFilledIn() {
        chooseIvanova();
        model.complaintProperty().set("Brakes squeal");

        assertThat(model.startAnother()).isFalse();
        assertThat(model.customerProperty().get()).isNotNull();
        assertThat(model.complaintProperty().get()).isEqualTo("Brakes squeal");

        model.dueInDays(4);
        model.accept();

        assertThat(model.startAnother()).isTrue();
        assertThat(model.acceptedProperty().get()).isNull();
        assertThat(model.customerProperty().get()).isNull();
        assertThat(model.complaintProperty().get()).isEmpty();
    }

    @Test
    void aBlankComplaintKeepsAcceptOff() {
        chooseIvanova();
        model.complaintProperty().set("   ");
        model.dueInDays(2);

        model.accept();

        assertThat(model.canAccept().get()).isFalse();
        assertThat(model.missingFieldsProperty().getValue()).containsExactly("intake.required.complaint");
        assertThat(model.acceptedProperty().get()).isNull();
        assertThat(orders.orders.all()).isEmpty();
    }

    @Test
    void refusesADueDateInThePast() {
        chooseIvanova();
        model.complaintProperty().set("Brakes squeal");
        model.dueDateProperty().set(TestWorkflow.TODAY.minusDays(1));

        model.accept();

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.dueDate.past");
        assertThat(IntakeViewModel.fieldOf(model.errorKeyProperty().get())).isEqualTo("dueDate");
        assertThat(model.acceptedProperty().get()).isNull();
        assertThat(model.canAccept().get()).isTrue();
    }

    @Test
    void aComplaintThatIsTooLongIsRefusedBesideItsFieldAndStays() {
        chooseIvanova();
        model.complaintProperty().set("x".repeat(501));
        model.dueInDays(4);

        model.accept();

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.complaint.tooLong");
        assertThat(IntakeViewModel.fieldOf("order.complaint.tooLong")).isEqualTo("complaint");
        assertThat(model.complaintProperty().get()).hasSize(501);
        assertThat(orders.orders.all()).isEmpty();
    }

    @Test
    void notesThatDoNotFitOnTheReceiptAreRefusedBesideTheirField() {
        chooseIvanova();
        model.complaintProperty().set("Brakes squeal");
        model.dueInDays(4);
        model.itemsLeftProperty().set("x".repeat(IntakeNotes.MAX_LENGTH + 1));

        model.accept();

        assertThat(model.errorKeyProperty().get()).isEqualTo("order.intake.itemsLeft.tooLong");
        assertThat(IntakeViewModel.fieldOf("order.intake.itemsLeft.tooLong")).isEqualTo("itemsLeft");
        assertThat(IntakeViewModel.fieldOf("order.intake.condition.tooLong")).isEqualTo("condition");
        assertThat(orders.orders.all()).isEmpty();

        model.itemsLeftProperty().set("Charger");
        model.accept();

        assertThat(model.acceptedProperty().get()).isNotNull();
    }

    @Test
    void theNotesAboutOneVehicleDoNotStayForAnother() {
        chooseIvanova();
        CustomerMatch.OwnedVehicle first = model.vehicleProperty().get();
        model.conditionProperty().set("Scratched frame");
        model.itemsLeftProperty().set("Charger");
        model.vehicleProperty()
                .set(new CustomerMatch.OwnedVehicle(
                        first.id(),
                        "Renamed",
                        first.type(),
                        first.brand(),
                        first.model(),
                        first.issueYear(),
                        first.colour(),
                        first.serialNumber(),
                        first.description(),
                        first.version()));
        assertThat(model.conditionProperty().get()).as("the same vehicle").isEqualTo("Scratched frame");

        model.openNewVehicle();
        model.newVehicle().nameProperty().set("Red Merida");
        model.saveNewVehicle();
        assertThat(model.vehicleProperty().get().id()).isNotEqualTo(first.id());
        assertThat(model.conditionProperty().get()).isEmpty();
        assertThat(model.itemsLeftProperty().get()).isEmpty();

        model.conditionProperty().set("No bell");
        model.changeCustomer();
        assertThat(model.conditionProperty().get()).as("another customer").isEmpty();
    }

    @Test
    void anUnexpectedFailureKeepsTheInputForAnotherTry() {
        chooseIvanova();
        IntakeViewModel failing = modelOn(new FailingBackground());
        failing.customerProperty().set(model.customerProperty().get());
        failing.vehicleProperty().set(model.vehicleProperty().get());
        failing.complaintProperty().set("Brakes squeal");
        failing.conditionProperty().set("Scratched frame");
        failing.dueInDays(4);

        failing.accept();

        assertThat(failing.acceptedProperty().get()).isNull();
        assertThat(failing.conditionProperty().get()).isEqualTo("Scratched frame");
        assertThat(failing.canAccept().get()).isTrue();
    }

    @Test
    void complaintProblemsPointAtTheComplaintAndOthersAtNoField() {
        assertThat(IntakeViewModel.fieldOf("order.complaint.missing")).isEqualTo("complaint");
        assertThat(IntakeViewModel.fieldOf("order.vehicle.busy")).isNull();
    }

    @Test
    void mechanicMayNotAcceptOrders() {
        chooseIvanova();
        model.complaintProperty().set("Brakes squeal");
        model.dueInDays(2);
        orders.session.switchTo(SwitchableActor.MECHANIC);

        model.accept();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(model.acceptedProperty().get()).isNull();
        assertThat(orders.orders.all()).isEmpty();
    }

    private void chooseIvanova() {
        search("Ivanova");
        model.choose(model.matches().getFirst());
    }

    private void search(String text) {
        model.queryProperty().set(text);
        model.search();
    }

    private CustomerMatch match(CustomerId id) {
        return people.show.handle(new ShowCustomer(id));
    }

    private IntakeViewModel modelOn(Background background) {
        return new IntakeViewModel(
                people.find,
                people.show,
                people.register,
                people.registerVehicle,
                orders.accept,
                people.vehicleChoices,
                people.addVehicleBrand,
                orders.clock,
                background);
    }

    @Test
    void aDoubleClickRegistersTheNewCustomerOnceAndACancelledOneIsNotChosen() {
        var held = new HeldBackground();
        IntakeViewModel slow = modelOn(held);
        typeNewCustomer(slow, "Sidorova");
        slow.saveNewCustomer();
        slow.saveNewCustomer();
        assertThat(held.waiting()).isOne();
        assertThat(slow.newCustomer().busyProperty().get()).isTrue();

        slow.newCustomer().cancel();
        typeNewCustomer(slow, "Orlova");
        slow.saveNewCustomer();
        assertThat(held.waiting()).as("the first is still being stored").isOne();
        held.finishAll();
        assertThat(slow.customerProperty().get()).as("cancelled meanwhile").isNull();
        assertThat(slow.newCustomer().surnameProperty().get()).isEqualTo("Orlova");

        slow.saveNewCustomer();
        held.finishAll();
        assertThat(slow.customerProperty().get().surname()).isEqualTo("Orlova");
    }

    @Test
    void aCustomerStoredButNotReadBackIsNotRegisteredAgain() {
        var held = new HeldBackground();
        IntakeViewModel slow = modelOn(held);
        typeNewCustomer(slow, "Sidorova");
        slow.saveNewCustomer();
        held.finishNext();
        // The read back fails, as it would on a busy database.
        Customer stored = people.customers.findRecentFirst(0, 100).stream()
                .filter(customer -> customer.surname().equals("Sidorova"))
                .findFirst()
                .orElseThrow();
        people.customers.deleteById(stored.id());
        held.finishNext();
        assertThat(slow.newCustomer().errorKeyProperty().get()).isEqualTo("customer.notFound");

        people.customers.save(stored);
        slow.saveNewCustomer();
        held.finishAll();

        assertThat(slow.customerProperty().get().surname()).isEqualTo("Sidorova");
    }

    @Test
    void aVehicleFormOpenedAnewWaitsForTheOneStillBeingStored() {
        chooseIvanova();
        var held = new HeldBackground();
        IntakeViewModel slow = modelOn(held);
        slow.choose(model.customerProperty().get());
        held.finishAll();
        slow.openNewVehicle();
        slow.newVehicle().nameProperty().set("Bike");
        slow.saveNewVehicle();
        slow.newVehicle().cancel();
        slow.openNewVehicle();
        slow.newVehicle().nameProperty().set("Blue bike");

        slow.saveNewVehicle();

        assertThat(held.waiting()).isOne();
    }

    private static void typeNewCustomer(IntakeViewModel intake, String surname) {
        intake.openNewCustomer();
        intake.newCustomer().surnameProperty().set(surname);
        intake.newCustomer().nameProperty().set("Vera");
        intake.newCustomer().phoneProperty().set("+375 33 111-22-3" + surname.length());
    }

    @Test
    void aMatchOfTheQueryBeforeIsNotTakenIn() {
        search("anna");
        CustomerMatch anna = model.matches().getFirst();

        model.queryProperty().set("29 999");
        model.chooseMatch(anna);
        assertThat(model.matchesAreCurrent()).isFalse();
        assertThat(model.customerProperty().get()).isNull();

        search("anna");
        model.chooseMatch(model.matches().getFirst());
        assertThat(model.customerProperty().get().id()).isEqualTo(ivanova);
    }
}

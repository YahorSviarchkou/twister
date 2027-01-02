package com.twister.workflow.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.vehicle.AddVehicleBrand;
import com.twister.workflow.vehicle.InMemoryVehicleTypes;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.VehicleBrandChoice;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Intake starts with finding the customer by phone or name, or registering a new one, through the real use cases. */
class CustomerIntakeScenarioTest {

    private final CustomerTestWorkflow workflow = new CustomerTestWorkflow();

    @Test
    void registeredCustomerIsFoundByAPhoneFragmentTypedWithSpaces() {
        CustomerId anna = workflow.register.handle(
                new RegisterCustomer(" Petrova ", "Anna", "", "+375 (29) 123-45-67", " anna@example.com "));
        VehicleBrandChoice cube = workflow.addVehicleBrand.handle(new AddVehicleBrand("Cube"));
        VehicleId blue = workflow.registerVehicle.handle(new RegisterVehicle(
                anna, "Blue Cube", null, "Aim", 2022, InMemoryVehicleTypes.BIKE, cube.id(), "WTU 123-A", "blue"));
        Instant lastVisit = Instant.parse("2026-11-30T09:00:00Z");
        workflow.visits.record(anna, new Visits(3, lastVisit));

        List<CustomerMatch> found = workflow.find.handle(new FindCustomers("+375 29 123", 10));

        assertThat(found)
                .containsExactly(new CustomerMatch(
                        anna,
                        "Petrova",
                        "Anna",
                        null,
                        "+375291234567",
                        "anna@example.com",
                        List.of(new OwnedVehicle(
                                blue, "Blue Cube", "BIKE", "Cube", "Aim", 2022, "blue", "WTU 123-A", null, 0)),
                        3,
                        lastVisit,
                        0));
        assertThat(found.getFirst().fullName()).isEqualTo("Petrova Anna");
    }

    @Test
    void customerIsFoundByWordsOfTheirName() {
        CustomerId anna = register("Petrova", "Anna", "Sergeevna", "+375291234567");
        register("Petrov", "Oleg", null, "+375297654321");
        register("Orlova", "Maria", null, null);

        List<CustomerMatch> found = workflow.find.handle(new FindCustomers("anna PETR", 10));

        assertThat(found).extracting(CustomerMatch::id).containsExactly(anna);
        assertThat(found.getFirst().fullName()).isEqualTo("Petrova Anna Sergeevna");
        assertThat(found.getFirst().vehicles()).isEmpty();
        assertThat(found.getFirst().orderCount()).isZero();
        assertThat(found.getFirst().lastVisit()).isNull();
    }

    @Test
    void searchReturnsAtMostTheLimitBySurname() {
        register("Petrova", "Anna", null, null);
        register("Orlova", "Anna", null, null);
        register("Smirnova", "Anna", null, null);

        assertThat(workflow.find.handle(new FindCustomers("Anna", 2)))
                .extracting(CustomerMatch::surname)
                .containsExactly("Orlova", "Petrova");
    }

    @Test
    void customerIsFoundByTheSerialNumberOfTheirVehicle() {
        CustomerId anna = register("Petrova", "Anna", null, "+375291234567");
        CustomerId maria = register("Orlova", "Maria", null, "+375297770000");
        CustomerId oleg = register("Smirnov", "Oleg", null, null);
        numbered(maria, "WTU 1234-56");
        numbered(maria, "WTU 1234-57");
        numbered(oleg, "SN-99");

        // Digits alone may be a phone, which comes first; with letters it is rather a number on a vehicle.
        assertThat(found("1234")).containsExactly(anna, maria);
        assertThat(found("wtu-1234")).containsExactly(maria, anna);
        assertThat(found("tel. 1234")).as("no such number").containsExactly(anna);
        assertThat(found("n99")).as("too short for a part of a number").isEmpty();
        assertThat(found("-")).as("every number with a hyphen").isEmpty();
    }

    @Test
    void aWholeSerialNumberComesFirstHoweverShortOrPlain() {
        CustomerId anna = register("Petrova", "Anna", null, "+375291234567");
        CustomerId maria = register("Orlova", "Maria", null, null);
        CustomerId oleg = register("Smirnov", "Oleg", null, null);
        numbered(maria, "1234");
        numbered(oleg, "A1");
        numbered(oleg, "ABCD");

        assertThat(workflow.find.handle(new FindCustomers("1234", 1)))
                .as("not pushed out by phones")
                .extracting(CustomerMatch::id)
                .containsExactly(maria);
        assertThat(found("a-1")).as("then the phone with a 1").containsExactly(oleg, anna);
        assertThat(found("abcd")).containsExactly(oleg);
    }

    private List<CustomerId> found(String text) {
        return workflow.find.handle(new FindCustomers(text, 10)).stream()
                .map(CustomerMatch::id)
                .toList();
    }

    private void numbered(CustomerId owner, String serialNumber) {
        workflow.registerVehicle.handle(
                new RegisterVehicle(owner, "Bike", null, null, null, null, null, serialNumber, null));
    }

    @Test
    void blankOrUnmatchedQueryFindsNobody() {
        register("Petrova", "Anna", null, "+375291234567");

        assertThat(workflow.find.handle(new FindCustomers("  ", 10))).isEmpty();
        assertThat(workflow.find.handle(new FindCustomers(null, 10))).isEmpty();
        assertThat(workflow.find.handle(new FindCustomers("+44 20", 10))).isEmpty();
        assertThatThrownBy(() -> new FindCustomers("Anna", 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void phoneOfAnotherCustomerIsTakenWithOrWithoutThePlus() {
        register("Petrova", "Anna", null, "+375 29 123 45 67");

        assertRefused(new RegisterCustomer("Orlova", "Maria", null, "375291234567", null), "customer.phone.taken");
        assertThat(workflow.customers.count()).isOne();
    }

    @Test
    void customerNeedsASurnameAndANameButNothingElse() {
        assertRefused(new RegisterCustomer(" ", "Anna", null, null, null), "customer.surname.missing");
        assertRefused(new RegisterCustomer("Petrova", null, null, null, null), "customer.name.missing");

        CustomerId anna = workflow.register.handle(new RegisterCustomer("Petrova", "Anna", null, " ", ""));

        assertThat(workflow.customers.findById(anna)).contains(new Customer(anna, "Petrova", "Anna", null, null, null));
    }

    @Test
    void textsThatAreTooLongAreRefusedByTheirField() {
        String name = "я".repeat(81);

        assertRefused(new RegisterCustomer(name, "Anna", null, null, null), "customer.surname.tooLong");
        assertRefused(new RegisterCustomer("Petrova", name, null, null, null), "customer.name.tooLong");
        assertRefused(new RegisterCustomer("Petrova", "Anna", name, null, null), "customer.patronymic.tooLong");
        assertRefused(
                new RegisterCustomer("Petrova", "Anna", null, null, "a".repeat(250) + "@b.by"),
                "customer.email.tooLong");
        register("я".repeat(80), "Anna", null, null);
    }

    @Test
    void malformedPhoneOrEmailIsRefused() {
        assertRefused(new RegisterCustomer("Petrova", "Anna", null, "call me", null), "customer.phone.invalid");
        assertRefused(new RegisterCustomer("Petrova", "Anna", null, "29+123", null), "customer.phone.invalid");
        assertRefused(new RegisterCustomer("Petrova", "Anna", null, "+ ()", null), "customer.phone.invalid");
        assertRefused(
                new RegisterCustomer("Petrova", "Anna", null, null, "anna.example.com"), "customer.email.invalid");
        assertRefused(new RegisterCustomer("Petrova", "Anna", null, null, "anna@example"), "customer.email.invalid");
        assertThat(workflow.customers.count()).isZero();
    }

    @Test
    void updateReplacesTheDetailsAndKeepsTheOwnPhone() {
        CustomerId anna = register("Petrova", "Anna", "Sergeevna", "+375291234567");

        workflow.update.handle(new UpdateCustomer(anna, 0, "Ivanova", "Anna", null, "+375 29 123 45 67", "a@b.by"));

        assertThat(workflow.customers.findById(anna))
                .contains(new Customer(anna, "Ivanova", "Anna", null, "+375291234567", "a@b.by", 1));
    }

    @Test
    void thePhoneOfACustomerStoredWithALongNameCanBeChanged() {
        String longName = "я".repeat(200);
        CustomerId anna = CustomerId.newId();
        workflow.customers.save(new Customer(anna, "Petrova", longName, null, null, null, 0));

        workflow.update.handle(new UpdateCustomer(
                anna,
                workflow.customers.findById(anna).orElseThrow().version(),
                "Petrova",
                longName,
                null,
                "+375291234567",
                null));

        assertThat(workflow.customers.findById(anna).orElseThrow())
                .returns("+375291234567", Customer::phone)
                .returns(longName, Customer::name);
    }

    @Test
    void updateFromAnOutdatedCopyIsRefused() {
        CustomerId anna = register("Petrova", "Anna", null, "+375291234567");
        workflow.update.handle(new UpdateCustomer(anna, 0, "Ivanova", "Anna", null, "+375291234567", null));

        assertThatThrownBy(() -> workflow.update.handle(
                        new UpdateCustomer(anna, 0, "Petrova", "Anna", null, "+375290000000", null)))
                .isInstanceOf(StaleDataException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("customer.stale"));
        assertThat(workflow.customers.findById(anna).orElseThrow().surname()).isEqualTo("Ivanova");

        workflow.update.handle(new UpdateCustomer(anna, 1, "Ivanova", "Anna", null, "+375290000000", null));
        assertThat(workflow.customers.findById(anna).orElseThrow().phone()).isEqualTo("+375290000000");
    }

    @Test
    void updateFollowsTheRulesOfRegistration() {
        CustomerId anna = register("Petrova", "Anna", null, "+375291234567");
        CustomerId maria = register("Orlova", "Maria", null, "+375297654321");

        assertThatThrownBy(() -> workflow.update.handle(
                        new UpdateCustomer(maria, 0, "Orlova", "Maria", null, "+375291234567", null)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("customer.phone.taken"));
        assertThatThrownBy(() -> workflow.update.handle(new UpdateCustomer(anna, 0, "Petrova", "", null, null, null)))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("customer.name.missing"));
        assertThat(workflow.customers.findById(maria).orElseThrow().phone()).isEqualTo("+375297654321");
    }

    @Test
    void unknownCustomerIsNotUpdated() {
        var command = new UpdateCustomer(CustomerId.newId(), 0, "Petrova", "Anna", null, null, null);

        assertThatThrownBy(() -> workflow.update.handle(command))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((NotFoundException) e).messageKey()).isEqualTo("customer.notFound"));
        assertThat(workflow.customers.count()).isZero();
    }

    private CustomerId register(String surname, String name, String patronymic, String phone) {
        return workflow.register.handle(new RegisterCustomer(surname, name, patronymic, phone, null));
    }

    private void assertRefused(RegisterCustomer command, String key) {
        assertThatThrownBy(() -> workflow.register.handle(command))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo(key));
    }
}

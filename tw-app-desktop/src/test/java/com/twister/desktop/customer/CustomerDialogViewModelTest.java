package com.twister.desktop.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.workflow.customer.CustomerCardTestWorkflow;
import com.twister.workflow.customer.ShowCustomer;
import com.twister.workflow.customer.UpdateCustomer;
import com.twister.workflow.order.support.SwitchableActor;
import org.junit.jupiter.api.Test;

class CustomerDialogViewModelTest {

    private final CustomerCardTestWorkflow workflow = new CustomerCardTestWorkflow();
    private final CustomerDialogViewModel model =
            new CustomerDialogViewModel(workflow.register, workflow.update, new DirectBackground());

    @Test
    void tracksMissingFieldsInFormOrder() {
        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly("customerDialog.surname", "customerDialog.name");

        model.surnameProperty().set("Petrova");
        model.nameProperty().set(" ");

        assertThat(model.missingFieldsProperty().getValue()).containsExactly("customerDialog.name");

        model.nameProperty().set("Anna");

        assertThat(model.missingFieldsProperty().getValue()).isEmpty();
    }

    @Test
    void registersANewCustomer() {
        model.surnameProperty().set("Petrova");
        model.nameProperty().set(" Anna ");
        model.phoneProperty().set("+375 (29) 123-45-67");

        model.save();

        CustomerId saved = model.savedProperty().get();
        assertThat(saved).isNotNull();
        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(workflow.customers.findById(saved))
                .contains(new Customer(saved, "Petrova", "Anna", null, "+375291234567", null));
    }

    @Test
    void contactsChangedMeanwhileAreNotOverwritten() {
        CustomerId anna = workflow.customer("Petrova", "Anna", "+375291234567");
        model.edit(workflow.show.handle(new ShowCustomer(anna)));
        workflow.update.handle(new UpdateCustomer(anna, 0, "Petrova", "Anna", null, "+375290000000", null));

        model.patronymicProperty().set("Sergeevna");
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("customer.stale");
        assertThat(model.savedProperty().get()).isNull();
        assertThat(workflow.customers.findById(anna).orElseThrow().phone()).isEqualTo("+375290000000");
    }

    @Test
    void changesTheContactsOfTheCustomerPicked() {
        CustomerId anna = workflow.customer("Petrova", "Anna", "+375291234567");
        model.edit(workflow.show.handle(new ShowCustomer(anna)));

        assertThat(model.phoneProperty().get()).isEqualTo("+375291234567");
        assertThat(model.emailProperty().get()).isEmpty();

        model.patronymicProperty().set("Sergeevna");
        model.emailProperty().set("anna@example.by");
        model.save();

        assertThat(model.savedProperty().get()).isEqualTo(anna);
        assertThat(workflow.customers.findById(anna).orElseThrow().email()).isEqualTo("anna@example.by");
        assertThat(workflow.customers.findById(anna).orElseThrow().patronymic()).isEqualTo("Sergeevna");
    }

    @Test
    void refusedDetailsStayOpenWithTheReason() {
        workflow.customer("Orlova", "Maria", "+375291234567");
        model.surnameProperty().set("Petrova");
        model.nameProperty().set("Anna");
        model.phoneProperty().set("375291234567");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("customer.phone.taken");
        assertThat(model.savedProperty().get()).isNull();

        model.phoneProperty().set("");
        model.emailProperty().set("anna@");
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("customer.email.invalid");
    }

    @Test
    void mechanicMayNotRegisterCustomers() {
        workflow.orders.session.switchTo(SwitchableActor.MECHANIC);
        model.surnameProperty().set("Petrova");
        model.nameProperty().set("Anna");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(workflow.customers.count()).isZero();
    }

    // Issue 221: a customer without a phone was registered twice.
    @Test
    void aDoubleClickRegistersTheCustomerOnce() {
        var held = new HeldBackground();
        var slow = new CustomerDialogViewModel(workflow.register, workflow.update, held);
        slow.surnameProperty().set("Petrova");
        slow.nameProperty().set("Anna");

        slow.save();
        slow.save();
        assertThat(slow.busyProperty().get()).isTrue();
        assertThat(held.waiting()).isOne();
        held.finishAll();
        slow.save();

        assertThat(slow.busyProperty().get()).isFalse();
        assertThat(slow.savedProperty().get()).isNotNull();
        assertThat(held.waiting()).as("already stored").isZero();
    }

    @Test
    void anUnexpectedFailureLetsThePersonTryAgain() {
        var failing = new CustomerDialogViewModel(workflow.register, workflow.update, new FailingBackground());
        failing.surnameProperty().set("Petrova");
        failing.nameProperty().set("Anna");

        failing.save();

        assertThat(failing.busyProperty().get()).isFalse();
    }
}

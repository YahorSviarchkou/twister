package com.twister.desktop.customer;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.FormFields.RequiredField;
import com.twister.domain.customer.CustomerId;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.RegisterCustomer;
import com.twister.workflow.customer.RegisterCustomerHandler;
import com.twister.workflow.customer.UpdateCustomer;
import com.twister.workflow.customer.UpdateCustomerHandler;
import java.util.List;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** Registers a customer or corrects one's contacts; the use cases clean and check the details. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class CustomerDialogViewModel {

    private final RegisterCustomerHandler register;
    private final UpdateCustomerHandler update;
    private final Operation saving;

    private final StringProperty surname = new SimpleStringProperty("");
    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty patronymic = new SimpleStringProperty("");
    private final StringProperty phone = new SimpleStringProperty("");
    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyObjectWrapper<CustomerId> saved = new ReadOnlyObjectWrapper<>();
    private final ObservableValue<List<String>> missingFields = FormFields.missingFields(
            new RequiredField(
                    "customerDialog.surname", surname.map(String::isBlank).orElse(true)),
            new RequiredField("customerDialog.name", name.map(String::isBlank).orElse(true)));
    private CustomerMatch editing;

    public CustomerDialogViewModel(
            RegisterCustomerHandler register, UpdateCustomerHandler update, Background background) {
        this.register = register;
        this.update = update;
        saving = new Operation(background);
    }

    /** Changes this customer instead of registering a new one. */
    public void edit(CustomerMatch customer) {
        editing = customer;
        surname.set(customer.surname());
        name.set(customer.name());
        patronymic.set(orEmpty(customer.patronymic()));
        phone.set(orEmpty(customer.phone()));
        email.set(orEmpty(customer.email()));
    }

    public void save() {
        if (saving.isRunning() || saved.get() != null) {
            return;
        }
        var form = new Form(editing, surname.get(), name.get(), patronymic.get(), phone.get(), email.get());
        saving.run(
                () -> store(form),
                stored -> {
                    errorKey.set(null);
                    saved.set(stored);
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    private CustomerId store(Form form) {
        if (form.editing() == null) {
            return register.handle(
                    new RegisterCustomer(form.surname(), form.name(), form.patronymic(), form.phone(), form.email()));
        }
        update.handle(new UpdateCustomer(
                form.editing().id(),
                form.editing().version(),
                form.surname(),
                form.name(),
                form.patronymic(),
                form.phone(),
                form.email()));
        return form.editing().id();
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }

    /** The form as it was when saved, so the background work does not read properties of the FX thread. */
    private record Form(
            CustomerMatch editing, String surname, String name, String patronymic, String phone, String email) {}

    /** Whether the form is being stored now; the window keeps open and its buttons wait. */
    public ReadOnlyBooleanProperty busyProperty() {
        return saving.runningProperty();
    }

    public StringProperty surnameProperty() {
        return surname;
    }

    public StringProperty nameProperty() {
        return name;
    }

    public ObservableValue<List<String>> missingFieldsProperty() {
        return missingFields;
    }

    public StringProperty patronymicProperty() {
        return patronymic;
    }

    public StringProperty phoneProperty() {
        return phone;
    }

    public StringProperty emailProperty() {
        return email;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The customer once stored, {@code null} before; the dialog closes then. */
    public ReadOnlyObjectProperty<CustomerId> savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

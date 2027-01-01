package com.twister.desktop.intake;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.FormFields.RequiredField;
import com.twister.domain.customer.CustomerId;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.RegisterCustomer;
import com.twister.workflow.customer.RegisterCustomerHandler;
import com.twister.workflow.customer.ShowCustomer;
import com.twister.workflow.customer.ShowCustomerHandler;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;

/** The inline form of the intake screen that registers a customer the search did not find. */
public class NewCustomerForm {

    // Keys of customer rules name the field: customer.<field>.<problem>, also under the screen's own prefix.
    private static final Pattern FIELD_KEY = Pattern.compile("(?:^|\\.)customer\\.(\\w+)\\.\\w+$");

    private final RegisterCustomerHandler register;
    private final ShowCustomerHandler show;
    private final Operation saving;

    private final BooleanProperty open = new SimpleBooleanProperty();
    private final StringProperty surname = new SimpleStringProperty("");
    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty patronymic = new SimpleStringProperty("");
    private final StringProperty phone = new SimpleStringProperty("");
    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    // Grows whenever the form is opened or closed, so a late answer can tell that its input is gone.
    private int entry;
    // Stored already, but not read back yet: trying again must not register the customer twice.
    private CustomerId registered;
    // Intake needs the phone as well as the names the customer record requires; see save.
    private final ObservableValue<List<String>> missingFields = FormFields.missingFields(
            new RequiredField(
                    "intake.customer.surname", surname.map(String::isBlank).orElse(true)),
            new RequiredField("intake.customer.name", name.map(String::isBlank).orElse(true)),
            new RequiredField(
                    "intake.customer.phone", phone.map(String::isBlank).orElse(true)));

    NewCustomerForm(RegisterCustomerHandler register, ShowCustomerHandler show, Background background) {
        this.register = register;
        this.show = show;
        saving = new Operation(background);
    }

    /** Opens the form empty, or with the phone or name the search was given. */
    public void open(String query) {
        clear();
        String typed = query == null ? "" : query.strip();
        if (typed.chars().anyMatch(Character::isDigit)) {
            phone.set(typed);
        } else {
            surname.set(typed);
        }
        open.set(true);
    }

    public void cancel() {
        clear();
    }

    /**
     * Registers the customer once and hands them over as the search would show them, with the details as stored. An
     * answer that comes after the form was closed is dropped: the search finds the customer. A form opened anew waits
     * until the one before is stored.
     *
     * @param onRegistered receives the new customer, who has no vehicles and no visits yet
     */
    public void save(Consumer<CustomerMatch> onRegistered) {
        if (saving.isRunning()) {
            return;
        }
        if (registered != null) {
            handOver(onRegistered);
            return;
        }
        // The workshop calls the customer when the vehicle is ready, so intake needs a phone the record may lack.
        if (phone.get().isBlank()) {
            errorKey.set("intake.customer.phone.missing");
            return;
        }
        var command = new RegisterCustomer(surname.get(), name.get(), patronymic.get(), phone.get(), email.get());
        int saved = entry;
        saving.run(
                () -> register.handle(command),
                id -> {
                    if (saved == entry) {
                        registered = id;
                        handOver(onRegistered);
                    }
                },
                refused -> {
                    if (saved == entry) {
                        errorKey.set(refused.messageKey());
                    }
                });
    }

    private void handOver(Consumer<CustomerMatch> onRegistered) {
        CustomerId id = registered;
        int saved = entry;
        saving.run(
                () -> show.handle(new ShowCustomer(id)),
                customer -> {
                    if (saved == entry) {
                        clear();
                        onRegistered.accept(customer);
                    }
                },
                refused -> {
                    if (saved == entry) {
                        errorKey.set(refused.messageKey());
                    }
                });
    }

    /** Whether something is typed that is not stored yet. */
    boolean hasInput() {
        return registered == null
                && Stream.of(surname, name, patronymic, phone, email)
                        .anyMatch(text -> text.get() != null && !text.get().isBlank());
    }

    private void clear() {
        entry++;
        registered = null;
        open.set(false);
        surname.set("");
        name.set("");
        patronymic.set("");
        phone.set("");
        email.set("");
        errorKey.set(null);
    }

    /**
     * The field a problem is about: {@code surname}, {@code name}, {@code patronymic}, {@code phone} or {@code email};
     * {@code null} if none.
     */
    static String fieldOf(String key) {
        if (key == null) {
            return null;
        }
        Matcher matcher = FIELD_KEY.matcher(key);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Whether the form is being stored now; its button waits. */
    public ReadOnlyBooleanProperty busyProperty() {
        return saving.runningProperty();
    }

    public BooleanProperty openProperty() {
        return open;
    }

    public StringProperty surnameProperty() {
        return surname;
    }

    public StringProperty nameProperty() {
        return name;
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

    /** Message keys of the required fields still blank, in the order of the form. */
    public ObservableValue<List<String>> missingFieldsProperty() {
        return missingFields;
    }
}

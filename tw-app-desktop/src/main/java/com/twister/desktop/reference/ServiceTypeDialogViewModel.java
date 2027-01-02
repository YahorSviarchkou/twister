package com.twister.desktop.reference;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.FormFields.RequiredField;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.AddServiceTypeHandler;
import com.twister.workflow.reference.ChangeServiceType;
import com.twister.workflow.reference.ChangeServiceTypeHandler;
import com.twister.workflow.reference.ServiceTypeRow;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** Adds a service to the price list or changes one; the price is typed as the selected language writes amounts. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class ServiceTypeDialogViewModel {

    private final AddServiceTypeHandler add;
    private final ChangeServiceTypeHandler change;
    private final Operation saving;
    private final Locale locale;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty description = new SimpleStringProperty("");
    private final StringProperty price = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private final ObservableValue<List<String>> missingFields = FormFields.missingFields(
            new RequiredField(
                    "serviceTypeDialog.name", name.map(String::isBlank).orElse(true)),
            new RequiredField(
                    "serviceTypeDialog.price", price.map(String::isBlank).orElse(true)));
    private ServiceTypeRow editing;
    private Long stored;

    public ServiceTypeDialogViewModel(
            AddServiceTypeHandler add, ChangeServiceTypeHandler change, Background background, FxMessages messages) {
        this.add = add;
        this.change = change;
        saving = new Operation(background);
        this.locale = messages.locale();
    }

    /** Changes this service instead of adding a new one. */
    public void edit(ServiceTypeRow service) {
        editing = service;
        name.set(service.name());
        description.set(service.description() == null ? "" : service.description());
        price.set(service.price() == null ? "" : MoneyFormat.format(service.price(), locale));
    }

    public void save() {
        if (saving.isRunning() || saved.get()) {
            return;
        }
        Money amount = null;
        if (!price.get().isBlank()) {
            Optional<Money> parsed = MoneyFormat.parse(price.get(), locale);
            if (parsed.isEmpty()) {
                errorKey.set("money.invalid");
                return;
            }
            amount = parsed.get();
        }
        // A blank price goes on as missing, so the use case names the problem.
        Supplier<Long> action = editing == null ? addWith(amount) : changeWith(editing, amount);
        saving.run(
                action,
                id -> {
                    stored = id;
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    private Supplier<Long> addWith(Money amount) {
        var command = new AddServiceType(name.get(), description.get(), amount);
        return () -> add.handle(command);
    }

    private Supplier<Long> changeWith(ServiceTypeRow seen, Money amount) {
        var command = new ChangeServiceType(seen.id(), seen.version(), name.get(), description.get(), amount);
        return () -> {
            change.handle(command);
            return seen.id();
        };
    }

    /** The id of the service added or changed by {@link #save()}, {@code null} until it is stored. */
    public Long stored() {
        return stored;
    }

    /** Whether the form is being stored now; the window keeps open and its buttons wait. */
    public ReadOnlyBooleanProperty busyProperty() {
        return saving.runningProperty();
    }

    public StringProperty nameProperty() {
        return name;
    }

    public ObservableValue<List<String>> missingFieldsProperty() {
        return missingFields;
    }

    public StringProperty descriptionProperty() {
        return description;
    }

    public StringProperty priceProperty() {
        return price;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Becomes true once the service is stored; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

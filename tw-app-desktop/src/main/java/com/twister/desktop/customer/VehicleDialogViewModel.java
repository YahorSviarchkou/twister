package com.twister.desktop.customer;

import com.twister.desktop.shared.Background;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import java.util.regex.Pattern;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** Registers a vehicle of a customer: a name to tell it apart, and optionally its model, year and a note. */
// TODO(tw-70): vehicle types and brands have no seed data and no screen yet, so this form leaves them out. Seed
//  bike, kick scooter and e-scooter in a migration and pick them here, as the intake (#53) will?
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class VehicleDialogViewModel {

    private static final Pattern YEAR = Pattern.compile("\\d{4}");

    private final RegisterVehicleHandler register;
    private final Background background;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty model = new SimpleStringProperty("");
    private final StringProperty year = new SimpleStringProperty("");
    private final StringProperty description = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyObjectWrapper<VehicleId> saved = new ReadOnlyObjectWrapper<>();
    private CustomerId owner;

    public VehicleDialogViewModel(RegisterVehicleHandler register, Background background) {
        this.register = register;
        this.background = background;
    }

    /** The customer the new vehicle belongs to; required before {@link #save()}. */
    public void forOwner(CustomerId owner) {
        this.owner = owner;
    }

    public void save() {
        String typedYear = year.get().strip();
        if (!typedYear.isEmpty() && !YEAR.matcher(typedYear).matches()) {
            errorKey.set("vehicleDialog.year.invalid");
            return;
        }
        var command = new RegisterVehicle(
                owner,
                name.get().strip(),
                blankToNull(description.get()),
                blankToNull(model.get()),
                typedYear.isEmpty() ? null : Integer.valueOf(typedYear),
                null,
                null,
                null,
                null,
                null);
        background.run(
                () -> register.handle(command),
                stored -> {
                    errorKey.set(null);
                    saved.set(stored);
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    public StringProperty nameProperty() {
        return name;
    }

    public StringProperty modelProperty() {
        return model;
    }

    /** The year it was made, four digits or blank. */
    public StringProperty yearProperty() {
        return year;
    }

    public StringProperty descriptionProperty() {
        return description;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The vehicle once registered, {@code null} before; the dialog closes then. */
    public ReadOnlyObjectProperty<VehicleId> savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

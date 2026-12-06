package com.twister.desktop.intake;

import com.twister.desktop.shared.Background;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.reference.Reference;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.vehicle.VehicleType;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import java.time.Clock;
import java.time.Year;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** The inline form of the intake screen that registers a vehicle the customer brought for the first time. */
public class NewVehicleForm {

    // Older vehicles are restored, not repaired: a year before this is a typo.
    private static final int FIRST_YEAR = 1900;

    private final RegisterVehicleHandler register;
    private final Background background;
    private final Clock clock;

    private final BooleanProperty open = new SimpleBooleanProperty();
    private final StringProperty name = new SimpleStringProperty("");
    private final ObjectProperty<VehicleType> type = new SimpleObjectProperty<>();
    private final ObjectProperty<VehicleBrand> brand = new SimpleObjectProperty<>();
    private final StringProperty model = new SimpleStringProperty("");
    private final StringProperty year = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ObservableList<VehicleType> types = FXCollections.observableArrayList();
    private final ObservableList<VehicleBrand> brands = FXCollections.observableArrayList();

    NewVehicleForm(RegisterVehicleHandler register, Background background, Clock clock) {
        this.register = register;
        this.background = background;
        this.clock = clock;
    }

    public void open() {
        clear();
        open.set(true);
    }

    public void cancel() {
        clear();
    }

    /**
     * Registers the vehicle for this customer.
     *
     * @param onRegistered receives the vehicle as the customer search would list it
     */
    public void save(CustomerId owner, Consumer<OwnedVehicle> onRegistered) {
        String typedYear = year.get().strip();
        Integer issueYear = typedYear.isEmpty() ? null : yearOf(typedYear);
        if (!typedYear.isEmpty() && issueYear == null) {
            errorKey.set("intake.vehicle.year.invalid");
            return;
        }
        var command = new RegisterVehicle(
                owner,
                name.get().strip(),
                null,
                blankAsNull(model.get()),
                issueYear,
                type.get(),
                brand.get(),
                null,
                null,
                null);
        background.run(
                () -> register.handle(command),
                id -> {
                    clear();
                    onRegistered.accept(owned(id, command));
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    /** The typed year, {@code null} if it is not one; next year's models are sold in autumn. */
    private Integer yearOf(String typed) {
        int value;
        try {
            value = Integer.parseInt(typed);
        } catch (NumberFormatException e) {
            return null;
        }
        return value < FIRST_YEAR || value > Year.now(clock).getValue() + 1 ? null : value;
    }

    private static OwnedVehicle owned(VehicleId id, RegisterVehicle command) {
        return new OwnedVehicle(id, command.name(), nameOf(command.type()), nameOf(command.brand()), command.model());
    }

    private static String nameOf(Reference reference) {
        return reference == null ? null : reference.getName();
    }

    private static String blankAsNull(String text) {
        return text.isBlank() ? null : text.strip();
    }

    private void clear() {
        open.set(false);
        name.set("");
        type.set(null);
        brand.set(null);
        model.set("");
        year.set("");
        errorKey.set(null);
    }

    public BooleanProperty openProperty() {
        return open;
    }

    public StringProperty nameProperty() {
        return name;
    }

    public ObjectProperty<VehicleType> typeProperty() {
        return type;
    }

    public ObjectProperty<VehicleBrand> brandProperty() {
        return brand;
    }

    public StringProperty modelProperty() {
        return model;
    }

    public StringProperty yearProperty() {
        return year;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The vehicle types to pick from, loaded with the screen. */
    public ObservableList<VehicleType> types() {
        return types;
    }

    public ObservableList<VehicleBrand> brands() {
        return brands;
    }
}

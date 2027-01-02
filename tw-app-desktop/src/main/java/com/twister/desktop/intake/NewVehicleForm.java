package com.twister.desktop.intake;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.FormFields.RequiredField;
import com.twister.desktop.vehicle.RepeatedName;
import com.twister.desktop.vehicle.TypeAndBrand;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.vehicle.AddVehicleBrandHandler;
import com.twister.workflow.vehicle.ListVehicleChoicesHandler;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import com.twister.workflow.vehicle.VehicleBrandChoice;
import java.time.Clock;
import java.time.Year;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.collections.ObservableList;

/** The inline form of the intake screen that registers a vehicle the customer brought for the first time. */
public class NewVehicleForm {

    // Older vehicles are restored, not repaired: a year before this is a typo.
    private static final int FIRST_YEAR = 1900;

    private final RegisterVehicleHandler register;
    private final Operation saving;
    private final Clock clock;
    private final TypeAndBrand typeAndBrand;

    private final BooleanProperty open = new SimpleBooleanProperty();
    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty model = new SimpleStringProperty("");
    private final StringProperty year = new SimpleStringProperty("");
    private final StringProperty serialNumber = new SimpleStringProperty("");
    private final StringProperty colour = new SimpleStringProperty("");
    private final BooleanBinding nameRepeated;
    private final StringProperty errorKey = new SimpleStringProperty();
    // Grows whenever the form is opened or closed, so a late answer can tell that its input is gone.
    private int entry;
    private final ObservableValue<List<String>> missingFields;

    /** @param owned the vehicles of the customer chosen, to warn about a repeated name */
    NewVehicleForm(
            RegisterVehicleHandler register,
            ListVehicleChoicesHandler choices,
            AddVehicleBrandHandler addBrand,
            Background background,
            Clock clock,
            ObservableList<OwnedVehicle> owned) {
        this.register = register;
        saving = new Operation(background);
        this.clock = clock;
        nameRepeated = RepeatedName.of(name, owned);
        typeAndBrand = new TypeAndBrand(choices, addBrand, background);
        missingFields = FormFields.missingFields(
                new RequiredField(
                        "intake.vehicle.type", typeAndBrand.typeProperty().isNull()),
                new RequiredField(
                        "intake.required.vehicleName", name.map(String::isBlank).orElse(true)));
    }

    /**
     * Loads the vehicle types and brands to pick from.
     *
     * @param onRefused receives the message key of a refusal
     */
    public void load(Consumer<String> onRefused) {
        typeAndBrand.load(onRefused);
    }

    public void open() {
        clear();
        open.set(true);
    }

    public void cancel() {
        clear();
    }

    /**
     * Registers the vehicle for this customer, adding a brand typed that is not known yet. An answer that comes after
     * the form was closed or opened anew leaves the form alone.
     *
     * @param onRegistered receives the vehicle as the customer search would list it
     * @param onFinished receives it as well, only if the form is still the one that was saved
     */
    public void save(CustomerId owner, Consumer<OwnedVehicle> onRegistered, Consumer<OwnedVehicle> onFinished) {
        if (saving.isRunning()) {
            return;
        }
        String typedYear = year.get().strip();
        Integer issueYear = typedYear.isEmpty() ? null : yearOf(typedYear);
        if (!typedYear.isEmpty() && issueYear == null) {
            errorKey.set("intake.vehicle.year.invalid");
            return;
        }
        String typedName = name.get().strip();
        String typedModel = blankAsNull(model.get());
        String typedSerialNumber = blankAsNull(serialNumber.get());
        String typedColour = blankAsNull(colour.get());
        TypeAndBrand.Picked picked = typeAndBrand.picked();
        int saved = entry;
        saving.run(
                () -> {
                    VehicleBrandChoice brand = typeAndBrand.brand(picked);
                    VehicleId id = register.handle(new RegisterVehicle(
                            owner,
                            typedName,
                            null,
                            typedModel,
                            issueYear,
                            picked.typeId(),
                            brand == null ? null : brand.id(),
                            typedSerialNumber,
                            typedColour));
                    return new OwnedVehicle(
                            id,
                            typedName,
                            picked.type() == null ? null : picked.type().code(),
                            brand == null ? null : brand.name(),
                            typedModel,
                            typedColour,
                            typedSerialNumber);
                },
                owned -> {
                    onRegistered.accept(owned);
                    if (saved == entry) {
                        clear();
                        onFinished.accept(owned);
                    }
                    typeAndBrand.load(errorKey::set);
                },
                refused -> {
                    if (saved == entry) {
                        errorKey.set(refused.messageKey());
                    }
                    // A new brand may have been added before the vehicle was refused.
                    typeAndBrand.load(errorKey::set);
                });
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

    private static String blankAsNull(String text) {
        return text.isBlank() ? null : text.strip();
    }

    /** Whether something is typed or picked that is not stored yet. */
    boolean hasInput() {
        return typeAndBrand.typeProperty().get() != null
                || Stream.of(name, model, year, serialNumber, colour, typeAndBrand.brandNameProperty())
                        .anyMatch(text -> text.get() != null && !text.get().isBlank());
    }

    private void clear() {
        entry++;
        open.set(false);
        name.set("");
        typeAndBrand.clear();
        model.set("");
        year.set("");
        serialNumber.set("");
        colour.set("");
        errorKey.set(null);
    }

    /** Whether the form is being stored now; its button waits. */
    public ReadOnlyBooleanProperty busyProperty() {
        return saving.runningProperty();
    }

    public BooleanProperty openProperty() {
        return open;
    }

    public StringProperty nameProperty() {
        return name;
    }

    public StringProperty modelProperty() {
        return model;
    }

    public StringProperty yearProperty() {
        return year;
    }

    /** The serial or frame number, optional. */
    public StringProperty serialNumberProperty() {
        return serialNumber;
    }

    public StringProperty colourProperty() {
        return colour;
    }

    /** Whether the customer already has a vehicle of the typed name; the form warns, and it can be saved. */
    public ObservableBooleanValue nameRepeatedProperty() {
        return nameRepeated;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Message keys of the required fields still blank. */
    public ObservableValue<List<String>> missingFieldsProperty() {
        return missingFields;
    }

    /** The type picked and the brand picked or typed, with what to pick from. */
    public TypeAndBrand typeAndBrand() {
        return typeAndBrand;
    }
}

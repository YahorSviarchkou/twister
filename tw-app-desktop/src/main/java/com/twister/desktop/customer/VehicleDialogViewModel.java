package com.twister.desktop.customer;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.FormFields.RequiredField;
import com.twister.desktop.vehicle.RepeatedName;
import com.twister.desktop.vehicle.TypeAndBrand;
import com.twister.desktop.vehicle.TypedYear;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.vehicle.AddVehicleBrandHandler;
import com.twister.workflow.vehicle.ChangeVehicle;
import com.twister.workflow.vehicle.ChangeVehicleHandler;
import com.twister.workflow.vehicle.ListVehicleChoicesHandler;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import com.twister.workflow.vehicle.VehicleBrandChoice;
import java.util.List;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Registers a vehicle of a customer or corrects a registered one: a name to tell it apart, and optionally its type, brand, model, year,
 * serial number, colour and a note.
 * A brand typed that is not known yet is added on save.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class VehicleDialogViewModel {

    private final RegisterVehicleHandler register;
    private final ChangeVehicleHandler change;
    private final Operation saving;
    private final TypeAndBrand typeAndBrand;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty model = new SimpleStringProperty("");
    private final StringProperty year = new SimpleStringProperty("");
    private final StringProperty serialNumber = new SimpleStringProperty("");
    private final StringProperty colour = new SimpleStringProperty("");
    private final StringProperty description = new SimpleStringProperty("");
    private final ObservableList<OwnedVehicle> owned = FXCollections.observableArrayList();
    private final BooleanBinding nameRepeated = RepeatedName.of(name, owned);
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyObjectWrapper<VehicleId> saved = new ReadOnlyObjectWrapper<>();
    private final ObservableValue<List<String>> missingFields;
    private CustomerId owner;
    private OwnedVehicle editing;

    public VehicleDialogViewModel(
            RegisterVehicleHandler register,
            ChangeVehicleHandler change,
            ListVehicleChoicesHandler choices,
            AddVehicleBrandHandler addBrand,
            Background background) {
        this.register = register;
        this.change = change;
        saving = new Operation(background);
        typeAndBrand = new TypeAndBrand(choices, addBrand, background);
        missingFields = FormFields.missingFields(
                new RequiredField(
                        "vehicleDialog.name", name.map(String::isBlank).orElse(true)),
                new RequiredField(
                        "vehicleDialog.type", typeAndBrand.typeProperty().isNull()));
    }

    /** Loads the vehicle types and brands to pick from. */
    public void load() {
        typeAndBrand.load(errorKey::set);
    }

    /**
     * The customer the new vehicle belongs to; required before {@link #save()} unless a vehicle is {@linkplain #edit edited}.
     *
     * @param vehicles those the customer already has, to warn about a repeated name
     */
    public void forOwner(CustomerId owner, List<OwnedVehicle> vehicles) {
        this.owner = owner;
        owned.setAll(vehicles);
    }

    /**
     * Changes this vehicle instead of registering a new one.
     *
     * @param vehicles all of the same customer, to warn about the name of another one
     */
    public void edit(OwnedVehicle vehicle, List<OwnedVehicle> vehicles) {
        editing = vehicle;
        owned.setAll(vehicles.stream()
                .filter(other -> !other.id().equals(vehicle.id()))
                .toList());
        name.set(vehicle.name());
        typeAndBrand.start(vehicle.type(), vehicle.brand());
        model.set(orEmpty(vehicle.model()));
        year.set(vehicle.issueYear() == null ? "" : vehicle.issueYear().toString());
        serialNumber.set(orEmpty(vehicle.serialNumber()));
        colour.set(orEmpty(vehicle.colour()));
        description.set(orEmpty(vehicle.description()));
    }

    public void save() {
        if (saving.isRunning() || saved.get() != null) {
            return;
        }
        var form = new Form(
                owner,
                editing,
                name.get(),
                typeAndBrand.picked(),
                model.get(),
                year.get(),
                serialNumber.get(),
                colour.get(),
                description.get());
        saving.run(
                () -> store(form),
                stored -> {
                    errorKey.set(null);
                    saved.set(stored);
                },
                refused -> {
                    errorKey.set(refused.messageKey());
                    // A new brand may have been added before the vehicle was refused.
                    load();
                });
    }

    private VehicleId store(Form form) {
        Integer issueYear = TypedYear.parse(form.year());
        VehicleBrandChoice brand = typeAndBrand.brand(form.picked());
        Long brandId = brand == null ? null : brand.id();
        if (form.editing() == null) {
            return register.handle(new RegisterVehicle(
                    form.owner(),
                    form.name(),
                    form.description(),
                    form.model(),
                    issueYear,
                    form.picked().typeId(),
                    brandId,
                    form.serialNumber(),
                    form.colour()));
        }
        change.handle(new ChangeVehicle(
                form.editing().id(),
                form.editing().version(),
                form.name(),
                form.description(),
                form.model(),
                issueYear,
                form.picked().typeId(),
                brandId,
                form.serialNumber(),
                form.colour()));
        return form.editing().id();
    }

    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }

    /** The form as it was when saved, so the background work does not read properties of the FX thread. */
    private record Form(
            CustomerId owner,
            OwnedVehicle editing,
            String name,
            TypeAndBrand.Picked picked,
            String model,
            String year,
            String serialNumber,
            String colour,
            String description) {}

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

    /** The type picked and the brand picked or typed, with what to pick from. */
    public TypeAndBrand typeAndBrand() {
        return typeAndBrand;
    }

    public StringProperty modelProperty() {
        return model;
    }

    /** The year it was made, four digits or blank. */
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

    public StringProperty descriptionProperty() {
        return description;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The vehicle once stored, {@code null} before; the dialog closes then. */
    public ReadOnlyObjectProperty<VehicleId> savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

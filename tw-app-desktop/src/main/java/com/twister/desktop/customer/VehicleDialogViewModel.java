package com.twister.desktop.customer;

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
import java.util.List;
import java.util.regex.Pattern;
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
 * Registers a vehicle of a customer: a name to tell it apart, and optionally its type, brand, model, year,
 * serial number, colour and a note.
 * A brand typed that is not known yet is added on save.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class VehicleDialogViewModel {

    private static final Pattern YEAR = Pattern.compile("\\d{4}");

    private final RegisterVehicleHandler register;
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

    public VehicleDialogViewModel(
            RegisterVehicleHandler register,
            ListVehicleChoicesHandler choices,
            AddVehicleBrandHandler addBrand,
            Background background) {
        this.register = register;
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
     * The customer the new vehicle belongs to; required before {@link #save()}.
     *
     * @param vehicles those the customer already has, to warn about a repeated name
     */
    public void forOwner(CustomerId owner, List<OwnedVehicle> vehicles) {
        this.owner = owner;
        owned.setAll(vehicles);
    }

    public void save() {
        if (saving.isRunning() || saved.get() != null) {
            return;
        }
        String typedYear = year.get().strip();
        if (!typedYear.isEmpty() && !YEAR.matcher(typedYear).matches()) {
            errorKey.set("vehicleDialog.year.invalid");
            return;
        }
        CustomerId forOwner = owner;
        String typedName = name.get().strip();
        String typedDescription = blankToNull(description.get());
        String typedModel = blankToNull(model.get());
        String typedSerialNumber = blankToNull(serialNumber.get());
        String typedColour = blankToNull(colour.get());
        Integer issueYear = typedYear.isEmpty() ? null : Integer.valueOf(typedYear);
        TypeAndBrand.Picked picked = typeAndBrand.picked();
        saving.run(
                () -> {
                    VehicleBrandChoice brand = typeAndBrand.brand(picked);
                    return register.handle(new RegisterVehicle(
                            forOwner,
                            typedName,
                            typedDescription,
                            typedModel,
                            issueYear,
                            picked.typeId(),
                            brand == null ? null : brand.id(),
                            typedSerialNumber,
                            typedColour));
                },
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

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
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

    /** The vehicle once registered, {@code null} before; the dialog closes then. */
    public ReadOnlyObjectProperty<VehicleId> savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

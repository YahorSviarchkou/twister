package com.twister.desktop.vehicle;

import com.twister.desktop.shared.Background;
import com.twister.workflow.vehicle.AddVehicleBrand;
import com.twister.workflow.vehicle.AddVehicleBrandHandler;
import com.twister.workflow.vehicle.ListVehicleChoices;
import com.twister.workflow.vehicle.ListVehicleChoicesHandler;
import com.twister.workflow.vehicle.VehicleBrandChoice;
import com.twister.workflow.vehicle.VehicleChoices;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/**
 * The type and brand fields of a vehicle form, shared by the intake and the customer card. The type is picked from the
 * stored ones; the brand is picked or typed, and a typed name that no brand has in any case is added when the vehicle
 * is saved.
 */
public class TypeAndBrand {

    private final ListVehicleChoicesHandler choices;
    private final AddVehicleBrandHandler addBrand;
    private final Background background;

    private final ObjectProperty<VehicleTypeChoice> type = new SimpleObjectProperty<>();
    private final StringProperty brandName = new SimpleStringProperty("");
    private final ObservableList<VehicleTypeChoice> types = FXCollections.observableArrayList();
    private final ObservableList<String> brandNames = FXCollections.observableArrayList();
    private List<VehicleBrandChoice> knownBrands = List.of();
    // The code of a stored type that is picked as soon as the types are loaded.
    private String storedType;

    public TypeAndBrand(ListVehicleChoicesHandler choices, AddVehicleBrandHandler addBrand, Background background) {
        this.choices = choices;
        this.addBrand = addBrand;
        this.background = background;
    }

    /**
     * Loads the types and brands to pick from, again after a save that may have added a brand.
     *
     * @param onRefused receives the message key of a refusal
     */
    public void load(Consumer<String> onRefused) {
        background.run(
                () -> choices.handle(new ListVehicleChoices()),
                this::show,
                refused -> onRefused.accept(refused.messageKey()));
    }

    private void show(VehicleChoices loaded) {
        knownBrands = loaded.brands();
        // Setting the items of a combo box keeps the value only if it is still among them; ids are what count.
        VehicleTypeChoice picked = type.get();
        types.setAll(loaded.types());
        type.set(
                picked == null
                        ? null
                        : loaded.types().stream()
                                .filter(choice -> choice.id() == picked.id())
                                .findFirst()
                                .orElse(null));
        pickStoredType();
        brandNames.setAll(loaded.brands().stream().map(VehicleBrandChoice::name).toList());
    }

    /**
     * Starts with what a vehicle has, before or after the types are loaded.
     *
     * @param typeCode {@code null} for no type; the same for the brand
     */
    public void start(String typeCode, String brand) {
        storedType = typeCode;
        pickStoredType();
        brandName.set(brand == null ? "" : brand);
    }

    private void pickStoredType() {
        types.stream()
                .filter(choice -> choice.code().equals(storedType))
                .findFirst()
                .ifPresent(choice -> {
                    type.set(choice);
                    storedType = null;
                });
    }

    /** What is picked now, read on the FX thread for a save that runs in the background. */
    public Picked picked() {
        return new Picked(type.get(), brandName.get(), knownBrands);
    }

    /**
     * The picked brand: a known one whose name matches in any case, else a new brand by the typed name; runs in the
     * background.
     *
     * @return {@code null} when no brand is typed
     * @throws com.twister.domain.shared.DomainException if the new brand is refused
     */
    public VehicleBrandChoice brand(Picked picked) {
        String typed = picked.brandName() == null ? "" : picked.brandName().strip();
        if (typed.isEmpty()) {
            return null;
        }
        String wanted = typed.toLowerCase(Locale.ROOT);
        List<VehicleBrandChoice> sameName = picked.knownBrands().stream()
                .filter(brand -> brand.name().toLowerCase(Locale.ROOT).equals(wanted))
                .toList();
        // Brands stored long ago may differ only in case; saving a vehicle must not move it to the other one.
        return sameName.stream()
                .filter(brand -> brand.name().equals(typed))
                .findFirst()
                .or(() -> sameName.stream().findFirst())
                .orElseGet(() -> addBrand.handle(new AddVehicleBrand(typed)));
    }

    public void clear() {
        type.set(null);
        brandName.set("");
    }

    public ObjectProperty<VehicleTypeChoice> typeProperty() {
        return type;
    }

    /** The brand as picked or typed. */
    public StringProperty brandNameProperty() {
        return brandName;
    }

    /** The types to pick from, in the order they were added. */
    public ObservableList<VehicleTypeChoice> types() {
        return types;
    }

    /** The names of the known brands. */
    public ObservableList<String> brandNames() {
        return brandNames;
    }

    /**
     * The fields when a form is saved.
     *
     * @param type {@code null} for no type
     * @param brandName as typed or picked, blank for no brand
     * @param knownBrands the brands loaded last, to match the typed name against
     */
    public record Picked(VehicleTypeChoice type, String brandName, List<VehicleBrandChoice> knownBrands) {

        public Picked {
            knownBrands = List.copyOf(knownBrands);
        }

        public Long typeId() {
            return type == null ? null : type.id();
        }
    }
}

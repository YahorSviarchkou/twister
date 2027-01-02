package com.twister.desktop.stock;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.FormFields.RequiredField;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareBrand;
import com.twister.workflow.stock.AddSpareBrandHandler;
import com.twister.workflow.stock.AddSpareHandler;
import com.twister.workflow.stock.AddSpareType;
import com.twister.workflow.stock.AddSpareTypeHandler;
import com.twister.workflow.stock.ChangeSpare;
import com.twister.workflow.stock.ChangeSpareHandler;
import com.twister.workflow.stock.ListSpareChoices;
import com.twister.workflow.stock.ListSpareChoicesHandler;
import com.twister.workflow.stock.SpareChoice;
import com.twister.workflow.stock.SpareChoices;
import com.twister.workflow.stock.SpareRow;
import com.twister.workflow.stock.StaleStockException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Adds a spare or changes one. The type and brand are picked from the existing ones or typed; a typed name that does
 * not exist yet is added as a new type or brand when the spare is saved.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class SpareDialogViewModel {

    // A count as typed: digits, with spaces between groups allowed.
    private static final Pattern COUNT = Pattern.compile("\\d{1,9}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u202F]");

    private final ListSpareChoicesHandler choices;
    private final AddSpareHandler add;
    private final ChangeSpareHandler change;
    private final AddSpareTypeHandler addType;
    private final AddSpareBrandHandler addBrand;
    private final Background background;
    private final Operation saving;
    private final Locale locale;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty typeName = new SimpleStringProperty("");
    private final StringProperty brandName = new SimpleStringProperty("");
    private final StringProperty description = new SimpleStringProperty("");
    private final StringProperty price = new SimpleStringProperty("");
    private final StringProperty quantity = new SimpleStringProperty("0");
    private final ObservableList<String> typeNames = FXCollections.observableArrayList();
    private final ObservableList<String> brandNames = FXCollections.observableArrayList();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private SpareChoices known = new SpareChoices(List.of(), List.of());
    private final ObservableValue<List<String>> missingFields = FormFields.missingFields(
            new RequiredField("spareDialog.name", name.map(String::isBlank).orElse(true)),
            new RequiredField("spareDialog.price", price.map(String::isBlank).orElse(true)),
            new RequiredField(
                    "spareDialog.required.quantity",
                    quantity.map(text -> SPACES.matcher(text).replaceAll("").isEmpty())
                            .orElse(true)));
    private SpareRow editing;
    private int seenQuantity;
    private boolean countRefused;
    private Long stored;

    public SpareDialogViewModel(
            ListSpareChoicesHandler choices,
            AddSpareHandler add,
            ChangeSpareHandler change,
            AddSpareTypeHandler addType,
            AddSpareBrandHandler addBrand,
            Background background,
            FxMessages messages) {
        this.choices = choices;
        this.add = add;
        this.change = change;
        this.addType = addType;
        this.addBrand = addBrand;
        this.background = background;
        saving = new Operation(background);
        this.locale = messages.locale();
    }

    /** Loads the types and brands to pick from. */
    public void load() {
        background.run(
                () -> choices.handle(new ListSpareChoices()),
                loaded -> {
                    known = loaded;
                    typeNames.setAll(
                            loaded.types().stream().map(SpareChoice::name).toList());
                    brandNames.setAll(
                            loaded.brands().stream().map(SpareChoice::name).toList());
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    /** Changes this spare instead of adding a new one. */
    public void edit(SpareRow spare) {
        editing = spare;
        seenQuantity = spare.stockQuantity();
        name.set(spare.name());
        typeName.set(spare.type() == null ? "" : spare.type().name());
        brandName.set(spare.brand() == null ? "" : spare.brand().name());
        description.set(spare.description() == null ? "" : spare.description());
        price.set(spare.price() == null ? "" : MoneyFormat.format(spare.price(), locale));
        quantity.set(Integer.toString(spare.stockQuantity()));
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
        String count = SPACES.matcher(quantity.get()).replaceAll("");
        if (!COUNT.matcher(count).matches()) {
            errorKey.set("spareDialog.quantity.invalid");
            return;
        }
        var form = new Form(
                name.get(),
                typeName.get(),
                brandName.get(),
                description.get(),
                amount,
                Integer.parseInt(count),
                newCount(Integer.parseInt(count)),
                editing,
                known);
        saving.run(
                () -> store(form),
                id -> {
                    stored = id;
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> {
                    errorKey.set(refused.messageKey());
                    if (refused instanceof StaleStockException stale) {
                        // The message asks to check the shelf; whatever number is saved next is the owner's answer,
                        // also one that happens to equal the stock now.
                        countRefused = true;
                        seenQuantity = stale.current();
                    }
                    // A type or brand may have been added before the spare was refused.
                    load();
                });
    }

    // An untouched number is no count: a repair may have changed the stock since the window opened.
    private ChangeSpare.Count newCount(int entered) {
        return countRefused || entered != seenQuantity ? new ChangeSpare.Count(entered, seenQuantity) : null;
    }

    private long store(Form form) {
        Long typeId = idOf(form.typeName(), form.known().types(), typed -> addType.handle(new AddSpareType(typed)));
        Long brandId =
                idOf(form.brandName(), form.known().brands(), typed -> addBrand.handle(new AddSpareBrand(typed)));
        if (form.editing() == null) {
            return add.handle(
                    new AddSpare(form.name(), typeId, brandId, form.description(), form.price(), form.quantity()));
        }
        change.handle(new ChangeSpare(
                form.editing().id(),
                form.editing().version(),
                form.name(),
                typeId,
                brandId,
                form.description(),
                form.price(),
                form.newCount()));
        return form.editing().id();
    }

    // A blank name is no choice; a known name in any case is that choice; any other name is added.
    private static Long idOf(String typed, List<SpareChoice> known, Function<String, SpareChoice> addNew) {
        if (typed == null || typed.isBlank()) {
            return null;
        }
        String name = typed.strip();
        return known.stream()
                .filter(choice -> choice.name().toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT)))
                .findFirst()
                .orElseGet(() -> addNew.apply(name))
                .id();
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

    /** The type as picked or typed. */
    public StringProperty typeNameProperty() {
        return typeName;
    }

    /** The brand as picked or typed. */
    public StringProperty brandNameProperty() {
        return brandName;
    }

    public StringProperty descriptionProperty() {
        return description;
    }

    public StringProperty priceProperty() {
        return price;
    }

    public StringProperty quantityProperty() {
        return quantity;
    }

    public ObservableList<String> typeNames() {
        return typeNames;
    }

    public ObservableList<String> brandNames() {
        return brandNames;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The id of the spare added or changed by {@link #save()}, {@code null} until it is stored. */
    public Long stored() {
        return stored;
    }

    /** Becomes true once the spare is stored; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }

    /** The form as it was when saved, so the background work does not read properties of the FX thread. */
    private record Form(
            String name,
            String typeName,
            String brandName,
            String description,
            Money price,
            int quantity,
            ChangeSpare.Count newCount,
            SpareRow editing,
            SpareChoices known) {}
}

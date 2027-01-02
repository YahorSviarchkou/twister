package com.twister.desktop.workshop;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.domain.access.Permission;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.access.NotSignedInException;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.workshop.ChangeWorkshop;
import com.twister.workflow.workshop.ChangeWorkshopHandler;
import com.twister.workflow.workshop.ShowWorkshop;
import com.twister.workflow.workshop.ShowWorkshopHandler;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The owner's form of the workshop's details and print settings, the workshop sections of the settings screen. It
 * opens with what is stored and saves over the version it showed, so a second owner's save in between is refused
 * instead of lost. The sections are shown only to whoever may change the workshop; the screen also opens for those who
 * manage the staff only, for its sign-in section.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class WorkshopViewModel {

    // Keys of workshop rules name the field: workshop.<field>.<problem>.
    private static final Pattern FIELD_KEY = Pattern.compile("^workshop\\.(\\w+)\\.\\w+$");

    private final ShowWorkshopHandler show;
    private final ChangeWorkshopHandler change;
    private final AccessPolicy access;
    private final CurrentActor actor;
    private final Background background;
    private final Operation saving;

    private final StringProperty name = new SimpleStringProperty("");
    private final StringProperty address = new SimpleStringProperty("");
    private final StringProperty phone = new SimpleStringProperty("");
    private final StringProperty email = new SimpleStringProperty("");
    private final StringProperty website = new SimpleStringProperty("");
    private final StringProperty taxId = new SimpleStringProperty("");
    private final StringProperty intakeTerms = new SimpleStringProperty("");
    private final StringProperty warranty = new SimpleStringProperty("");
    private final ObjectProperty<Currency> currency = new SimpleObjectProperty<>();
    private final ObjectProperty<PaperFormat> paperFormat = new SimpleObjectProperty<>(PaperFormat.A4);
    private final BooleanProperty loaded = new SimpleBooleanProperty();
    private final ReadOnlyBooleanWrapper mayManage = new ReadOnlyBooleanWrapper();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final StringBinding errorField = Bindings.createStringBinding(() -> fieldOf(errorKey.get()), errorKey);
    private final StringProperty doneKey = new SimpleStringProperty();
    private long version;

    public WorkshopViewModel(
            ShowWorkshopHandler show,
            ChangeWorkshopHandler change,
            AccessPolicy access,
            CurrentActor actor,
            Background background) {
        this.show = show;
        this.change = change;
        this.access = access;
        this.actor = actor;
        this.background = background;
        saving = new Operation(background);
    }

    /**
     * Works out whether the person may change the workshop, at once so the sections do not pop in, and fills the form
     * with the stored workshop; empty, on A4, before the owner first saved it.
     */
    public void load() {
        mayManage.set(allows(Permission.WORKSHOP_MANAGE));
        background.run(
                () -> show.handle(new ShowWorkshop()), this::fill, refused -> errorKey.set(refused.messageKey()));
    }

    public void save() {
        if (saving.isRunning()) {
            return;
        }
        ChangeWorkshop command = typed();
        saving.run(
                () -> change.handle(command),
                stored -> {
                    if (typed().equals(command)) {
                        fill(stored);
                    } else {
                        // Typed on while it was stored: that stays for the next save.
                        version = stored.version();
                        errorKey.set(null);
                    }
                    doneKey.set(null);
                    doneKey.set("workshopScreen.saved");
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    private ChangeWorkshop typed() {
        return new ChangeWorkshop(
                name.get(),
                address.get(),
                phone.get(),
                email.get(),
                website.get(),
                taxId.get(),
                intakeTerms.get(),
                warranty.get(),
                paperFormat.get(),
                currency.get(),
                version);
    }

    // The policy decides from the roles in memory, as the menu does. Nobody signed in: the screen loads behind the
    // lock.
    private boolean allows(Permission permission) {
        try {
            return access.allows(actor.current(), permission);
        } catch (NotSignedInException locked) {
            return false;
        }
    }

    private void fill(Workshop workshop) {
        WorkshopDetails details = workshop.details();
        name.set(details == null ? "" : details.name());
        address.set(details == null ? "" : text(details.address()));
        phone.set(details == null ? "" : text(details.phone()));
        email.set(details == null ? "" : text(details.email()));
        website.set(details == null ? "" : text(details.website()));
        taxId.set(details == null ? "" : text(details.taxId()));
        intakeTerms.set(details == null ? "" : text(details.intakeTerms()));
        warranty.set(details == null ? "" : text(details.warranty()));
        currency.set(workshop.currency());
        paperFormat.set(workshop.paperFormat());
        version = workshop.version();
        errorKey.set(null);
        loaded.set(true);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String fieldOf(String key) {
        if (key == null) {
            return null;
        }
        Matcher matcher = FIELD_KEY.matcher(key);
        return matcher.find() ? matcher.group(1) : null;
    }

    public StringProperty nameProperty() {
        return name;
    }

    public StringProperty addressProperty() {
        return address;
    }

    public StringProperty phoneProperty() {
        return phone;
    }

    public StringProperty emailProperty() {
        return email;
    }

    public StringProperty websiteProperty() {
        return website;
    }

    public StringProperty taxIdProperty() {
        return taxId;
    }

    public StringProperty intakeTermsProperty() {
        return intakeTerms;
    }

    public StringProperty warrantyProperty() {
        return warranty;
    }

    /** What the amounts are in, {@code null} until chosen. */
    public ObjectProperty<Currency> currencyProperty() {
        return currency;
    }

    /** The currencies in use in some country that amounts can be in, by their code. */
    public static List<Currency> currencies() {
        return Arrays.stream(Locale.getISOCountries())
                .map(country -> Currency.getInstance(Locale.of("", country)))
                .filter(currency -> currency != null && Workshop.supports(currency))
                .distinct()
                .sorted(Comparator.comparing(Currency::getCurrencyCode))
                .toList();
    }

    public ObjectProperty<PaperFormat> paperFormatProperty() {
        return paperFormat;
    }

    /** Whether the workshop sections and their save are shown: the person may change the workshop. */
    public ReadOnlyBooleanProperty mayManageProperty() {
        return mayManage.getReadOnlyProperty();
    }

    /** Whether the workshop is being stored now; the button waits. */
    public ReadOnlyBooleanProperty savingProperty() {
        return saving.runningProperty();
    }

    /** Whether the stored workshop is shown, so saving cannot overwrite it with an empty form. */
    public ReadOnlyBooleanProperty loadedProperty() {
        return loaded;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /**
     * The field the last problem is about, as named in its key ({@code name}, {@code taxId}, {@code intakeTerms},
     * …); {@code null} if none.
     */
    public StringBinding errorField() {
        return errorField;
    }

    /** The message key of the last success, set again for each one. */
    public StringProperty doneKeyProperty() {
        return doneKey;
    }
}

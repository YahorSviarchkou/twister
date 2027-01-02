package com.twister.desktop.intake;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.ui.DateFields;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.FormFields.RequiredField;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.shared.DomainException;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.customer.FindCustomers;
import com.twister.workflow.customer.FindCustomersHandler;
import com.twister.workflow.customer.RegisterCustomerHandler;
import com.twister.workflow.customer.ShowCustomer;
import com.twister.workflow.customer.ShowCustomerHandler;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.AcceptOrderHandler;
import com.twister.workflow.order.AcceptedOrder;
import com.twister.workflow.vehicle.AddVehicleBrandHandler;
import com.twister.workflow.vehicle.ListVehicleChoicesHandler;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The front desk takes a vehicle in (tw-docs/diagrams/seq-1-bike-intake.mmd): finds or registers the customer, picks
 * or registers the vehicle, writes down the complaint, promises a day and accepts the order.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class IntakeViewModel {

    /** The most customers the search lists; a longer list means the desk should type more. */
    static final int SEARCH_LIMIT = 20;

    private final FindCustomersHandler find;
    private final ShowCustomerHandler show;
    private final AcceptOrderHandler accept;
    private final Clock clock;
    private final Background background;
    private final NewCustomerForm newCustomer;
    private final NewVehicleForm newVehicle;

    private final StringProperty query = new SimpleStringProperty("");
    private final ObservableList<CustomerMatch> matches = FXCollections.observableArrayList();
    // What the matches were found by.
    private String matchedQuery;
    private final BooleanProperty nobodyFound = new SimpleBooleanProperty();
    private final ObjectProperty<CustomerMatch> customer = new SimpleObjectProperty<>();
    private final ObservableList<OwnedVehicle> vehicles = FXCollections.observableArrayList();
    private final ObjectProperty<OwnedVehicle> vehicle = new SimpleObjectProperty<>();
    private final StringProperty complaint = new SimpleStringProperty("");
    private final StringProperty condition = new SimpleStringProperty("");
    private final StringProperty itemsLeft = new SimpleStringProperty("");
    private final ObjectProperty<LocalDate> dueDate = new SimpleObjectProperty<>();
    private final BooleanProperty dueDateTyped = new SimpleBooleanProperty();
    private final Operation accepting;
    private final ObjectProperty<AcceptedOrder> accepted = new SimpleObjectProperty<>();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ObjectBinding<List<String>> missingFields;
    private final BooleanBinding canAccept;

    public IntakeViewModel(
            FindCustomersHandler find,
            ShowCustomerHandler show,
            RegisterCustomerHandler registerCustomer,
            RegisterVehicleHandler registerVehicle,
            AcceptOrderHandler accept,
            ListVehicleChoicesHandler vehicleChoices,
            AddVehicleBrandHandler addVehicleBrand,
            Clock clock,
            Background background) {
        this.find = find;
        this.show = show;
        this.accept = accept;
        this.clock = clock;
        this.background = background;
        accepting = new Operation(background);
        ReadOnlyBooleanProperty busy = accepting.runningProperty();
        newCustomer = new NewCustomerForm(registerCustomer, show, background);
        newVehicle = new NewVehicleForm(registerVehicle, vehicleChoices, addVehicleBrand, background, clock, vehicles);
        // The customer signs for the notes, so those about one vehicle must not stay for another.
        vehicle.addListener((observable, before, now) -> {
            if (before != null && (now == null || !now.id().equals(before.id()))) {
                clearNotes();
            }
        });
        ObjectBinding<List<String>> lacking = FormFields.missingFields(
                new RequiredField("intake.required.customer", customer.isNull()),
                // The form for a new vehicle hides the vehicles to choose from, so the one chosen before does not
                // count.
                new RequiredField("intake.required.vehicle", vehicle.isNull().or(newVehicle.openProperty())),
                new RequiredField(
                        "intake.required.complaint",
                        complaint.map(String::isBlank).orElse(true)),
                new RequiredField("intake.required.due", dueDate.isNull().and(dueDateTyped.not())));
        // Nothing is missing while the order is being accepted or once it is.
        missingFields = Bindings.createObjectBinding(
                () -> busy.get() || accepted.get() != null ? List.of() : lacking.get(), lacking, busy, accepted);
        canAccept = Bindings.createBooleanBinding(
                () -> lacking.get().isEmpty() && accepted.get() == null && !busy.get(), lacking, accepted, busy);
    }

    /** Loads the vehicle types and brands the new vehicle form offers. */
    public void load() {
        newVehicle.load(errorKey::set);
    }

    /** Looks for customers by the {@linkplain #queryProperty() query}; the screen calls it once typing pauses. */
    public void search() {
        String text = query.get();
        if (text == null || text.isBlank()) {
            matches.clear();
            nobodyFound.set(false);
            return;
        }
        background.run(
                () -> find.handle(new FindCustomers(text, SEARCH_LIMIT)),
                found -> {
                    // A slow answer to an earlier query must not replace the list of the current one.
                    if (text.equals(query.get())) {
                        matches.setAll(found);
                        matchedQuery = text;
                        nobodyFound.set(found.isEmpty());
                    }
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    /**
     * Starts with a customer picked elsewhere, for example on the customers screen.
     *
     * @param vehicleId the vehicle to pick as well, {@code null} to leave the choice to the desk
     */
    public void startFor(CustomerId customerId, VehicleId vehicleId) {
        background.run(
                () -> show.handle(new ShowCustomer(customerId)),
                match -> {
                    choose(match);
                    match.vehicles().stream()
                            .filter(owned -> owned.id().equals(vehicleId))
                            .findFirst()
                            .ifPresent(vehicle::set);
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    /** Takes in a customer from the matches, unless the query has changed since and they belong to the old one. */
    public void chooseMatch(CustomerMatch match) {
        if (match != null && matchesAreCurrent()) {
            choose(match);
        }
    }

    /** Whether the matches answer the query as it stands; while typing they are of the query before. */
    public boolean matchesAreCurrent() {
        return !matches.isEmpty() && query.get().equals(matchedQuery);
    }

    /** Takes this customer in; their only vehicle is picked at once. */
    public void choose(CustomerMatch match) {
        customer.set(match);
        vehicles.setAll(match.vehicles());
        vehicle.set(match.vehicles().size() == 1 ? match.vehicles().getFirst() : null);
        newCustomer.cancel();
        newVehicle.cancel();
        errorKey.set(null);
    }

    /** Back to the search, for another customer. */
    public void changeCustomer() {
        customer.set(null);
        vehicles.clear();
        vehicle.set(null);
        newVehicle.cancel();
        // The matches are from before the vehicles registered since; until they are read again none can be chosen.
        matchedQuery = null;
        search();
    }

    public void openNewCustomer() {
        newCustomer.open(query.get());
    }

    public void saveNewCustomer() {
        newCustomer.save(this::choose);
    }

    public void openNewVehicle() {
        if (customer.get() != null) {
            newVehicle.open();
        }
    }

    public void saveNewVehicle() {
        CustomerMatch owner = customer.get();
        if (owner == null) {
            return;
        }
        newVehicle.save(
                owner.id(),
                added -> {
                    // The desk may have moved on to another customer; the vehicle is stored and found next time.
                    CustomerMatch now = customer.get();
                    if (now != null && now.id().equals(owner.id())) {
                        vehicles.add(added);
                    }
                },
                // After a cancelled form it is only offered: the desk may mean another vehicle by now.
                vehicle::set);
    }

    /** The workshop's calendar day, the one the due date may not be before. */
    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Promises the vehicle back this many days from today. */
    public void dueInDays(int days) {
        dueDate.set(today().plusDays(days));
    }

    /** The day of the customer's last visit in the workshop's calendar, {@code null} without visits. */
    public LocalDate lastVisitDay(CustomerMatch match) {
        Instant last = match.lastVisit();
        return last == null ? null : LocalDate.ofInstant(last, clock.getZone());
    }

    public void accept() {
        if (!canAccept.get() || dueDate.get() == null) {
            return;
        }
        IntakeNotes notes;
        try {
            notes = new IntakeNotes(condition.get(), itemsLeft.get());
        } catch (DomainException tooLong) {
            errorKey.set(tooLong.messageKey());
            return;
        }
        var command = new AcceptOrder(
                customer.get().id(),
                vehicle.get().id().asSubject(),
                complaint.get().strip(),
                notes,
                dueDate.get());
        errorKey.set(null);
        // Nothing typed is lost after a failure: the desk can try again.
        accepting.run(() -> accept.handle(command), accepted::set, refused -> errorKey.set(refused.messageKey()));
    }

    /**
     * Asked for a new order while this intake is shown: after an accepted order clears it for the next one, as "next
     * intake" does; an intake still being filled in stays as it is, so nothing typed is lost.
     *
     * @return whether the screen was cleared
     */
    public boolean startAnother() {
        if (accepted.get() == null) {
            return false;
        }
        newIntake();
        return true;
    }

    /**
     * Whether something typed here is not stored: the order until it is accepted, or a customer or vehicle being
     * registered. A customer and a vehicle only picked are found again at once.
     */
    public boolean hasUnsavedInput() {
        return accepted.get() == null
                && (Stream.of(complaint, condition, itemsLeft)
                                .anyMatch(text ->
                                        text.get() != null && !text.get().isBlank())
                        || dueDate.get() != null
                        || dueDateTyped.get()
                        || newCustomer.hasInput()
                        || newVehicle.hasInput());
    }

    /** Clears the screen for the next customer. */
    public void newIntake() {
        accepted.set(null);
        query.set("");
        matches.clear();
        nobodyFound.set(false);
        changeCustomer();
        newCustomer.cancel();
        complaint.set("");
        clearNotes();
        dueDate.set(null);
        errorKey.set(null);
    }

    private void clearNotes() {
        condition.set("");
        itemsLeft.set("");
    }

    public StringProperty queryProperty() {
        return query;
    }

    public ObservableList<CustomerMatch> matches() {
        return matches;
    }

    /** True once a search for the current query found nobody, so the desk registers the customer. */
    public BooleanProperty nobodyFoundProperty() {
        return nobodyFound;
    }

    public ObjectProperty<CustomerMatch> customerProperty() {
        return customer;
    }

    /** The vehicles of the chosen customer, with those registered during this intake. */
    public ObservableList<OwnedVehicle> vehicles() {
        return vehicles;
    }

    public ObjectProperty<OwnedVehicle> vehicleProperty() {
        return vehicle;
    }

    public StringProperty complaintProperty() {
        return complaint;
    }

    /** Scratches and missing parts of the vehicle, optional; the customer signs for them. */
    public StringProperty conditionProperty() {
        return condition;
    }

    /** What stays with the vehicle, such as a charger or a key, optional. */
    public StringProperty itemsLeftProperty() {
        return itemsLeft;
    }

    public ObjectProperty<LocalDate> dueDateProperty() {
        return dueDate;
    }

    /**
     * True while the date field holds text that is a date, also before the field has read it: the button may then be
     * pressed, and the screen reads the field first.
     */
    public BooleanProperty dueDateTypedProperty() {
        return dueDateTyped;
    }

    /** True while the order is being accepted. */
    public ReadOnlyBooleanProperty busyProperty() {
        return accepting.runningProperty();
    }

    /** The accepted order, {@code null} until then. */
    public ObjectProperty<AcceptedOrder> acceptedProperty() {
        return accepted;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Customer, vehicle, complaint and due date are given, and the order is not accepted yet. */
    public BooleanBinding canAccept() {
        return canAccept;
    }

    /**
     * Message keys of what accepting still lacks, in the order of the form; empty while the order is being accepted
     * and once it is.
     */
    public ObservableValue<List<String>> missingFieldsProperty() {
        return missingFields;
    }

    /** The field a problem of accepting is about: {@code null} if none. */
    static String fieldOf(String key) {
        return switch (key) {
            case String value when value.startsWith("order.complaint.") -> "complaint";
            case String value when value.startsWith("order.intake.condition.") -> "condition";
            case String value when value.startsWith("order.intake.itemsLeft.") -> "itemsLeft";
            case String value
            when value.startsWith("order.dueDate.") || value.equals(DateFields.UNREADABLE) -> "dueDate";
            case null, default -> null;
        };
    }

    public NewCustomerForm newCustomer() {
        return newCustomer;
    }

    public NewVehicleForm newVehicle() {
        return newVehicle;
    }
}

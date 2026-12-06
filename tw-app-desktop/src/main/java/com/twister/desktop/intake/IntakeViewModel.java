package com.twister.desktop.intake;

import com.twister.desktop.shared.Background;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.vehicle.VehicleType;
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
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import com.twister.workflow.vehicle.VehicleBrandService;
import com.twister.workflow.vehicle.VehicleTypeService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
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
    private final VehicleTypeService vehicleTypes;
    private final VehicleBrandService vehicleBrands;
    private final Clock clock;
    private final Background background;
    private final NewCustomerForm newCustomer;
    private final NewVehicleForm newVehicle;

    private final StringProperty query = new SimpleStringProperty("");
    private final ObservableList<CustomerMatch> matches = FXCollections.observableArrayList();
    private final BooleanProperty nobodyFound = new SimpleBooleanProperty();
    private final ObjectProperty<CustomerMatch> customer = new SimpleObjectProperty<>();
    private final ObservableList<OwnedVehicle> vehicles = FXCollections.observableArrayList();
    private final ObjectProperty<OwnedVehicle> vehicle = new SimpleObjectProperty<>();
    private final StringProperty complaint = new SimpleStringProperty("");
    private final ObjectProperty<LocalDate> dueDate = new SimpleObjectProperty<>();
    private final BooleanProperty busy = new SimpleBooleanProperty();
    private final ObjectProperty<AcceptedOrder> accepted = new SimpleObjectProperty<>();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final BooleanBinding canAccept;

    public IntakeViewModel(
            FindCustomersHandler find,
            ShowCustomerHandler show,
            RegisterCustomerHandler registerCustomer,
            RegisterVehicleHandler registerVehicle,
            AcceptOrderHandler accept,
            VehicleTypeService vehicleTypes,
            VehicleBrandService vehicleBrands,
            Clock clock,
            Background background) {
        this.find = find;
        this.show = show;
        this.accept = accept;
        this.vehicleTypes = vehicleTypes;
        this.vehicleBrands = vehicleBrands;
        this.clock = clock;
        this.background = background;
        newCustomer = new NewCustomerForm(registerCustomer, show, background);
        newVehicle = new NewVehicleForm(registerVehicle, background, clock);
        canAccept = Bindings.createBooleanBinding(
                () -> customer.get() != null
                        && vehicle.get() != null
                        && !complaint.get().isBlank()
                        && dueDate.get() != null
                        && accepted.get() == null
                        && !busy.get(),
                customer,
                vehicle,
                complaint,
                dueDate,
                accepted,
                busy);
    }

    /** Loads the vehicle types and brands the new vehicle form offers. */
    public void load() {
        background.run(
                () -> new References(vehicleTypes.getAll(), vehicleBrands.getAll()),
                loaded -> {
                    newVehicle.types().setAll(loaded.types());
                    newVehicle.brands().setAll(loaded.brands());
                },
                refused -> errorKey.set(refused.messageKey()));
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
        newVehicle.save(owner.id(), added -> {
            vehicles.add(added);
            vehicle.set(added);
        });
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
        if (!canAccept.get()) {
            return;
        }
        var command = new AcceptOrder(
                customer.get().id(),
                vehicle.get().id().asSubject(),
                complaint.get().strip(),
                dueDate.get());
        busy.set(true);
        errorKey.set(null);
        background.run(
                () -> accept.handle(command),
                order -> {
                    busy.set(false);
                    accepted.set(order);
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                });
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
        dueDate.set(null);
        errorKey.set(null);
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

    public ObjectProperty<LocalDate> dueDateProperty() {
        return dueDate;
    }

    /** True while the order is being accepted. */
    public BooleanProperty busyProperty() {
        return busy;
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

    public NewCustomerForm newCustomer() {
        return newCustomer;
    }

    public NewVehicleForm newVehicle() {
        return newVehicle;
    }

    private record References(List<VehicleType> types, List<VehicleBrand> brands) {}
}

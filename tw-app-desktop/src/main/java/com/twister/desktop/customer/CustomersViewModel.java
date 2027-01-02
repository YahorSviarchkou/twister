package com.twister.desktop.customer;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.IntakeStarter;
import com.twister.domain.access.Permission;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.customer.CustomerPage;
import com.twister.workflow.customer.FindCustomers;
import com.twister.workflow.customer.FindCustomersHandler;
import com.twister.workflow.customer.ListCustomers;
import com.twister.workflow.customer.ListCustomersHandler;
import com.twister.workflow.customer.ShowCustomer;
import com.twister.workflow.customer.ShowCustomerHandler;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.ShowCustomerOrders;
import com.twister.workflow.order.ShowCustomerOrdersHandler;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.vehicle.ServiceRecord;
import com.twister.workflow.vehicle.ShowServiceBook;
import com.twister.workflow.vehicle.ShowServiceBookHandler;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The customers screen: every customer a page at a time, the most recent first, or those a search finds; the card of
 * the customer picked with their contacts, vehicles and orders, and the service book of the vehicle picked. Everybody
 * reads it; who may change customers or start an order is decided by the person's roles. The card stays closed, so
 * the list has the whole width, until the person clicks a customer or stores one.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class CustomersViewModel {

    /** Customers on one page of the list, and listed for one search; a narrower search finds the others. */
    static final int LIMIT = 50;

    private final FindCustomersHandler find;
    private final ListCustomersHandler list;
    private final ShowCustomerHandler show;
    private final ShowCustomerOrdersHandler customerOrders;
    private final ShowServiceBookHandler serviceBook;
    private final AccessPolicy access;
    private final CurrentActor actor;
    private final Background background;

    private final ObservableList<CustomerMatch> customers = FXCollections.observableArrayList();
    private final ReadOnlyObjectWrapper<Pager> pager = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper emptyKey = new ReadOnlyStringWrapper();
    private final ObjectProperty<CustomerMatch> selected = new SimpleObjectProperty<>();
    private final ReadOnlyBooleanWrapper cardOpen = new ReadOnlyBooleanWrapper();
    private final ObservableList<OwnedVehicle> vehicles = FXCollections.observableArrayList();
    private final ObjectProperty<OwnedVehicle> selectedVehicle = new SimpleObjectProperty<>();
    private final ObservableList<BoardRow> orders = FXCollections.observableArrayList();
    private final ReadOnlyObjectWrapper<Money> ordersTotal = new ReadOnlyObjectWrapper<>();
    private final ObservableList<ServiceRecord> book = FXCollections.observableArrayList();
    private final ReadOnlyBooleanWrapper mayManage = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper mayStartOrder = new ReadOnlyBooleanWrapper();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final StringProperty doneKey = new SimpleStringProperty();

    private String query = "";
    private int offset;
    private Consumer<OrderId> opener = id -> {};
    private IntakeStarter intake;
    private boolean shownBefore;
    // While the list is replaced the table may drop its selection for a moment; that must not close the card.
    private boolean replacing;
    // Each read takes the next number; an answer to an older one is stale and dropped.
    private long searches;
    private long orderReads;
    private long bookReads;

    public CustomersViewModel(
            FindCustomersHandler find,
            ListCustomersHandler list,
            ShowCustomerHandler show,
            ShowCustomerOrdersHandler customerOrders,
            ShowServiceBookHandler serviceBook,
            AccessPolicy access,
            CurrentActor actor,
            Background background) {
        this.find = find;
        this.list = list;
        this.show = show;
        this.customerOrders = customerOrders;
        this.serviceBook = serviceBook;
        this.access = access;
        this.actor = actor;
        this.background = background;
        selected.addListener((observable, before, now) -> {
            customerPicked(before, now);
            if (now == null && !replacing) {
                cardOpen.set(false);
            }
        });
        selectedVehicle.addListener((observable, before, now) -> {
            if (before != null && (now == null || !before.id().equals(now.id()))) {
                book.clear();
            }
            readBook();
        });
    }

    /**
     * The screen is on show: works out what the person may do and reads the list, the first page of every customer at
     * first; coming back, reads the list and the card again, as others may have changed them meanwhile.
     */
    public void shown() {
        background.run(
                () -> new Allowed(
                        access.allows(actor.current(), Permission.CUSTOMER_MANAGE),
                        access.allows(actor.current(), Permission.ORDER_ACCEPT)),
                allowed -> {
                    mayManage.set(allowed.manage());
                    mayStartOrder.set(intake != null && allowed.accept());
                },
                refused -> errorKey.set(refused.messageKey()));
        readList();
        if (shownBefore) {
            refreshCard();
        }
        shownBefore = true;
    }

    /**
     * Lists the customers matching the text: a phone fragment if it has a digit, otherwise name words. The customer
     * picked stays picked if the new list has them.
     *
     * @param text blank lists every customer from the first page on
     */
    public void search(String text) {
        String next = text == null ? "" : text.strip();
        if (next.equals(query)) {
            return;
        }
        query = next;
        offset = 0;
        readList();
    }

    /** Shows the next page of every customer, if there is one. */
    public void nextPage() {
        Pager now = pager.get();
        if (now != null && now.hasNext()) {
            offset = now.from() - 1 + LIMIT;
            readList();
        }
    }

    /** Shows this page of every customer, counted from 1. */
    public void openPage(int page) {
        Pager now = pager.get();
        if (now != null && page >= 1 && page <= now.pages() && page != now.page()) {
            offset = (page - 1) * LIMIT;
            readList();
        }
    }

    /** Shows the previous page of every customer, if there is one. */
    public void previousPage() {
        Pager now = pager.get();
        if (now != null && now.hasPrevious()) {
            offset = Math.max(0, now.from() - 1 - LIMIT);
            readList();
        }
    }

    /**
     * After the customer dialog stored a customer: shows them as stored, at the top of the list if the search did not
     * find them, and picks them.
     */
    public void customerSaved(CustomerId id) {
        doneKey.set(null);
        doneKey.set("customers.saved");
        readCustomer(id, null);
    }

    /** After the vehicle dialog registered a vehicle of the customer picked: shows it and picks it. */
    public void vehicleAdded(VehicleId id) {
        vehicleStored(id, "customers.vehicle.added");
    }

    /** After the vehicle dialog changed a vehicle of the customer picked: shows it as stored. */
    public void vehicleChanged(VehicleId id) {
        vehicleStored(id, "customers.vehicle.saved");
    }

    private void vehicleStored(VehicleId id, String done) {
        CustomerMatch customer = selected.get();
        if (customer == null) {
            return;
        }
        doneKey.set(null);
        doneKey.set(done);
        readCustomer(customer.id(), id);
    }

    /**
     * After a dialog was closed without saving a change. It may have been refused because its data was out of date, so
     * the customer is read again: otherwise the dialog would open with the same old data.
     */
    public void changeGivenUp() {
        if (selected.get() != null) {
            readCustomer(selected.get().id(), null);
        }
    }

    /**
     * Orders changed somewhere: the card reads its orders and the service book again, as a changed order may also be a
     * new one of this customer.
     */
    public void ordersChanged(Set<OrderId> changed) {
        if (selected.get() != null) {
            refreshCard();
        }
    }

    /** Opens the card of the customer picked, if there is one: the person clicked them, keys alone do not open it. */
    public void openCard() {
        if (selected.get() != null) {
            cardOpen.set(true);
        }
    }

    /** Closes the card and lets the customer go, so that their orders and service book are no longer read. */
    public void closeCard() {
        cardOpen.set(false);
        selected.set(null);
    }

    /** Opens the order card through what {@link #setOpener} gave. */
    public void openOrder(OrderId id) {
        if (id != null) {
            opener.accept(id);
        }
    }

    /** What opening an order does: the screen decides where its card appears. */
    public void setOpener(Consumer<OrderId> opener) {
        this.opener = Objects.requireNonNull(opener);
    }

    /**
     * Where a new order for the customer starts; {@code null} while the app has no intake, which hides the button.
     * Set it before {@link #shown()}.
     */
    public void setIntakeStarter(IntakeStarter intake) {
        this.intake = intake;
    }

    /** Starts a new order for the customer picked, with the vehicle picked if there is one. */
    public void startOrder() {
        CustomerMatch customer = selected.get();
        if (customer == null || !mayStartOrder.get()) {
            return;
        }
        OwnedVehicle vehicle = selectedVehicle.get();
        intake.startFor(customer.id(), vehicle == null ? null : vehicle.id());
    }

    private void readList() {
        long search = ++searches;
        String text = query;
        errorKey.set(null);
        if (text.isEmpty()) {
            int from = offset;
            background.run(
                    () -> list.handle(new ListCustomers(from, LIMIT)),
                    page -> {
                        if (search == searches) {
                            showPage(page);
                        }
                    },
                    refused -> fail(search == searches, refused));
        } else {
            background.run(
                    () -> find.handle(new FindCustomers(text, LIMIT)),
                    found -> {
                        if (search == searches) {
                            pager.set(null);
                            emptyKey.set("customers.empty.notFound");
                            showList(found);
                        }
                    },
                    refused -> fail(search == searches, refused));
        }
    }

    // The list may have shrunk meanwhile, so the page that came back says where it is.
    private void showPage(CustomerPage page) {
        offset = page.offset();
        int size = page.customers().size();
        pager.set(page.total() == 0 ? null : new Pager(offset + 1, offset + size, page.total()));
        emptyKey.set("customers.empty.none");
        showList(page.customers());
    }

    // A customer the new list no longer has is let go, and their card closes.
    private void showList(List<CustomerMatch> found) {
        CustomerMatch before = selected.get();
        replace(() -> {
            customers.setAll(found);
            selected.set(before == null ? null : byId(found, before.id()));
        });
        if (selected.get() == null) {
            cardOpen.set(false);
        }
    }

    private void readCustomer(CustomerId id, VehicleId pickVehicle) {
        errorKey.set(null);
        CustomerMatch before = selected.get();
        background.run(
                () -> show.handle(new ShowCustomer(id)),
                customer -> {
                    // Someone else picked meanwhile stays picked.
                    boolean pick = sameCustomer(before, selected.get());
                    replace(() -> {
                        int index = indexOf(customer.id());
                        if (index < 0) {
                            customers.addFirst(customer);
                            countNewCustomer();
                        } else {
                            customers.set(index, customer);
                        }
                        if (pick) {
                            selected.set(customer);
                        }
                    });
                    if (!pick) {
                        return;
                    }
                    cardOpen.set(true);
                    if (pickVehicle != null) {
                        selectedVehicle.set(vehicleById(pickVehicle));
                    }
                },
                refused -> fail(sameCustomer(before, selected.get()), refused));
    }

    // Without a search the list had every customer of its page, so this one is new; they stand above the page until the
    // list is read again, and the pages count them.
    private void countNewCustomer() {
        if (!query.isEmpty()) {
            return;
        }
        Pager now = pager.get();
        pager.set(
                now == null
                        ? new Pager(1, 1, 1)
                        : new Pager(now.from(), Math.min(now.to() + 1, now.from() - 1 + LIMIT), now.total() + 1));
    }

    private static boolean sameCustomer(CustomerMatch before, CustomerMatch now) {
        return before == null ? now == null : now != null && before.id().equals(now.id());
    }

    private void replace(Runnable change) {
        replacing = true;
        try {
            change.run();
        } finally {
            replacing = false;
        }
    }

    // The same customer read again keeps the vehicle picked; another one starts with their first vehicle.
    private void customerPicked(CustomerMatch before, CustomerMatch now) {
        OwnedVehicle vehicleBefore = selectedVehicle.get();
        vehicles.setAll(now == null ? List.of() : now.vehicles());
        boolean same = before != null && now != null && before.id().equals(now.id());
        if (!same) {
            // Nothing of another customer stays in sight while the orders are read, or if reading them fails.
            orders.clear();
            ordersTotal.set(null);
        }
        OwnedVehicle keep = same && vehicleBefore != null ? vehicleById(vehicleBefore.id()) : null;
        selectedVehicle.set(keep != null ? keep : vehicles.isEmpty() ? null : vehicles.getFirst());
        readOrders();
    }

    private void refreshCard() {
        readOrders();
        readBook();
    }

    private void readOrders() {
        long read = ++orderReads;
        CustomerMatch customer = selected.get();
        if (customer == null) {
            orders.clear();
            ordersTotal.set(null);
            return;
        }
        errorKey.set(null);
        background.run(
                () -> customerOrders.handle(new ShowCustomerOrders(customer.id())),
                rows -> {
                    if (read == orderReads) {
                        orders.setAll(rows);
                        ordersTotal.set(total(rows));
                    }
                },
                refused -> fail(read == orderReads, refused));
    }

    private void readBook() {
        long read = ++bookReads;
        OwnedVehicle vehicle = selectedVehicle.get();
        if (vehicle == null) {
            book.clear();
            return;
        }
        errorKey.set(null);
        background.run(
                () -> serviceBook.handle(new ShowServiceBook(vehicle.id())),
                records -> {
                    if (read == bookReads) {
                        book.setAll(records);
                    }
                },
                refused -> fail(read == bookReads, refused));
    }

    // An outdated read has nothing to tell.
    private void fail(boolean latest, DomainException refused) {
        if (latest) {
            // Reads that run together may fail for the same reason; each is told.
            errorKey.set(null);
            errorKey.set(refused.messageKey());
        }
    }

    // A cancelled order still charges its diagnosis and the work done before.
    private static Money total(List<BoardRow> rows) {
        return rows.stream().map(row -> row.balance().charged()).reduce(Money.ZERO, Money::plus);
    }

    private int indexOf(CustomerId id) {
        for (int i = 0; i < customers.size(); i++) {
            if (customers.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private static CustomerMatch byId(List<CustomerMatch> list, CustomerId id) {
        return list.stream()
                .filter(customer -> customer.id().equals(id))
                .findFirst()
                .orElse(null);
    }

    private OwnedVehicle vehicleById(VehicleId id) {
        return vehicles.stream()
                .filter(vehicle -> vehicle.id().equals(id))
                .findFirst()
                .orElse(null);
    }

    /** The page of every customer or the customers the last search found, and any customer stored since. */
    public ObservableList<CustomerMatch> customers() {
        return customers;
    }

    /** Where the page shown is among every customer; {@code null} for a search and while there are no customers. */
    public ReadOnlyObjectProperty<Pager> pagerProperty() {
        return pager.getReadOnlyProperty();
    }

    /**
     * The message key that explains an empty list: no customers at all, or nobody found; {@code null} until the first
     * list is read.
     */
    public ReadOnlyStringProperty emptyKeyProperty() {
        return emptyKey.getReadOnlyProperty();
    }

    /** The customer whose card is shown, {@code null} for none. */
    public ObjectProperty<CustomerMatch> selectedProperty() {
        return selected;
    }

    /** Whether the card of the customer picked is on show; closed while no customer is picked. */
    public ReadOnlyBooleanProperty cardOpenProperty() {
        return cardOpen.getReadOnlyProperty();
    }

    /** The vehicles of the customer picked. */
    public ObservableList<OwnedVehicle> vehicles() {
        return vehicles;
    }

    /** The vehicle whose service book is shown, {@code null} for none. */
    public ObjectProperty<OwnedVehicle> selectedVehicleProperty() {
        return selectedVehicle;
    }

    /** Every order of the customer picked, newest first. */
    public ObservableList<BoardRow> orders() {
        return orders;
    }

    /** What the customer's orders that are not cancelled come to, {@code null} while no customer is picked. */
    public ReadOnlyObjectProperty<Money> ordersTotalProperty() {
        return ordersTotal.getReadOnlyProperty();
    }

    /** The service book of the vehicle picked, newest first. */
    public ObservableList<ServiceRecord> serviceBook() {
        return book;
    }

    /** Whether the person may register customers, change them and add vehicles; known once shown. */
    public ReadOnlyBooleanProperty mayManageProperty() {
        return mayManage.getReadOnlyProperty();
    }

    /** Whether the app has an intake and the person may accept orders; known once shown. */
    public ReadOnlyBooleanProperty mayStartOrderProperty() {
        return mayStartOrder.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The message key of the last success, set again for each one. */
    public StringProperty doneKeyProperty() {
        return doneKey;
    }

    /**
     * The customers on the page shown, counted from 1 among every customer.
     *
     * @param from the position of the first customer on the page
     * @param to the position of the last one
     * @param total how many customers there are
     */
    public record Pager(int from, int to, int total) {

        /** The page shown, counted from 1. */
        public int page() {
            return Math.ceilDiv(from, LIMIT);
        }

        public int pages() {
            return Math.ceilDiv(total, LIMIT);
        }

        public boolean hasPrevious() {
            return from > 1;
        }

        public boolean hasNext() {
            return to < total;
        }
    }

    private record Allowed(boolean manage, boolean accept) {}
}

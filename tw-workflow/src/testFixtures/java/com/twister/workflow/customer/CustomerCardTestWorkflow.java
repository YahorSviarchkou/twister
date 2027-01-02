package com.twister.workflow.customer;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.shared.StatusChange;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.domain.vehicle.VehicleId;
import com.twister.workflow.dao.reference.InMemoryReferenceDao;
import com.twister.workflow.order.AcceptOrder;
import com.twister.workflow.order.ShowCustomerOrdersHandler;
import com.twister.workflow.order.support.TestWorkflow;
import com.twister.workflow.vehicle.AddVehicleBrandHandler;
import com.twister.workflow.vehicle.ChangeVehicleHandler;
import com.twister.workflow.vehicle.InMemoryVehicleDao;
import com.twister.workflow.vehicle.InMemoryVehicleTypes;
import com.twister.workflow.vehicle.ListVehicleChoicesHandler;
import com.twister.workflow.vehicle.RegisterVehicle;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import com.twister.workflow.vehicle.ShowServiceBookHandler;
import com.twister.workflow.vehicle.VehicleChanges;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the customer card uses, wired by hand over in-memory ports on top of the order {@link TestWorkflow}: customers,
 * their vehicles, their orders and each vehicle's service book. Vehicles are the subjects of orders, and the visits
 * come from the stored orders, as in the assembled app. The person signed in is {@code orders.session}.
 */
public class CustomerCardTestWorkflow {

    public final TestWorkflow orders = new TestWorkflow();
    public final InMemoryCustomerDao customers = orders.customers;
    /** Registers each saved vehicle as a subject orders may be opened for, as {@code VehicleSubjects} does. */
    public final InMemoryVehicleDao vehicles = new InMemoryVehicleDao() {
        @Override
        public Vehicle save(Vehicle vehicle) {
            Vehicle saved = super.save(vehicle);
            orders.subjects.register(saved.id().asSubject(), saved.name(), saved.owner());
            return saved;
        }
    };

    /** The seeded types: bike, kick scooter, e-scooter. */
    public final InMemoryVehicleTypes vehicleTypes = new InMemoryVehicleTypes();

    public final InMemoryReferenceDao<VehicleBrand> vehicleBrands = new InMemoryReferenceDao<>();
    public final CustomerVisits visits = this::visitsOf;
    public final FindCustomersHandler find;
    public final ListCustomersHandler list;
    public final ShowCustomerHandler show;
    public final RegisterCustomerHandler register;
    public final UpdateCustomerHandler update;
    public final RegisterVehicleHandler registerVehicle;
    public final ChangeVehicleHandler changeVehicle;
    public final ListVehicleChoicesHandler vehicleChoices;
    public final AddVehicleBrandHandler addVehicleBrand;
    public final ShowCustomerOrdersHandler customerOrders = orders.customerOrders;
    public final ShowServiceBookHandler serviceBook;

    public CustomerCardTestWorkflow() {
        var vehicleChanges =
                new VehicleChanges(vehicleTypes, vehicleBrands, orders.session, orders.access, orders.clock);
        var changes = new CustomerChanges(customers, orders.session, orders.access);
        customers.visitsFrom(visits);
        find = new FindCustomersHandler(customers, vehicles, visits, orders.session, orders.access);
        list = new ListCustomersHandler(customers, vehicles, visits, orders.session, orders.access);
        show = new ShowCustomerHandler(customers, vehicles, visits, orders.session, orders.access);
        register = new RegisterCustomerHandler(customers, changes);
        update = new UpdateCustomerHandler(customers, changes);
        registerVehicle = new RegisterVehicleHandler(vehicles, customers, vehicleChanges);
        changeVehicle = new ChangeVehicleHandler(vehicles, vehicleChanges);
        vehicleChoices = new ListVehicleChoicesHandler(vehicleTypes, vehicleBrands, orders.session, orders.access);
        addVehicleBrand = new AddVehicleBrandHandler(vehicleBrands, orders.session, orders.access);
        serviceBook = new ShowServiceBookHandler(vehicles, orders.queries, orders.session, orders.access, orders.clock);
    }

    /** Registers a customer as the person signed in, at the clock's instant. */
    public CustomerId customer(String surname, String name, String phone) {
        return register.handle(new RegisterCustomer(surname, name, null, phone, null));
    }

    /** Registers a vehicle of the customer, with only a name, as the person signed in. */
    public VehicleId vehicle(CustomerId owner, String name) {
        return registerVehicle.handle(new RegisterVehicle(owner, name, null, null, null, null, null, null, null));
    }

    /** Accepts an order for the customer's vehicle, due four days after the clock's day. */
    public OrderId order(CustomerId customer, VehicleId vehicle, String complaint) {
        LocalDate due = LocalDate.now(orders.clock).plusDays(4);
        return orders.accept
                .handle(new AcceptOrder(customer, vehicle.asSubject(), complaint, IntakeNotes.NONE, due))
                .id();
    }

    // As the storage adapter counts them: every order, and the latest acceptance or handover.
    private Map<CustomerId, Visits> visitsOf(Collection<CustomerId> wanted) {
        Map<CustomerId, Visits> found = new HashMap<>();
        for (CustomerId customer : wanted) {
            List<RepairOrder> theirs = orders.orders.all().stream()
                    .filter(order -> order.customerId().equals(customer))
                    .toList();
            if (!theirs.isEmpty()) {
                Instant last = theirs.stream()
                        .flatMap(order -> order.history().stream())
                        .filter(change -> Set.of(OrderStatus.ACCEPTED, OrderStatus.HANDED_OVER)
                                .contains(change.to()))
                        .map(StatusChange::at)
                        .max(Comparator.naturalOrder())
                        .orElse(null);
                found.put(customer, new Visits(theirs.size(), last));
            }
        }
        return found;
    }
}

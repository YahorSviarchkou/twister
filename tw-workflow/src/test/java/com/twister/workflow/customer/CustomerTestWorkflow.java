package com.twister.workflow.customer;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.vehicle.VehicleBrand;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.access.AccessTestWorkflow.MovingClock;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.dao.reference.InMemoryReferenceDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.vehicle.AddVehicleBrandHandler;
import com.twister.workflow.vehicle.ChangeVehicleHandler;
import com.twister.workflow.vehicle.InMemoryVehicleDao;
import com.twister.workflow.vehicle.InMemoryVehicleTypes;
import com.twister.workflow.vehicle.ListVehicleChoicesHandler;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import com.twister.workflow.vehicle.VehicleChanges;
import java.util.EnumSet;
import java.util.Set;

/** The customer use cases and vehicle registration wired by hand over in-memory ports. */
class CustomerTestWorkflow {

    static final Actor OWNER = new Actor(UserId.newId(), "Owner", EnumSet.of(Role.OWNER));
    static final Actor FRONT_DESK = new Actor(UserId.newId(), "Front desk", Set.of(Role.FRONT_DESK));
    static final Actor MECHANIC = new Actor(UserId.newId(), "Mechanic", Set.of(Role.MECHANIC));

    /** Stands still until a test moves it; customers are registered at its instant. */
    final MovingClock clock = new MovingClock();

    final InMemoryCustomerDao customers = new InMemoryCustomerDao(clock);
    final InMemoryVehicleDao vehicles = new InMemoryVehicleDao();
    final InMemoryCustomerVisits visits = new InMemoryCustomerVisits();
    final InMemoryVehicleTypes vehicleTypes = new InMemoryVehicleTypes();
    final InMemoryReferenceDao<VehicleBrand> vehicleBrands = new InMemoryReferenceDao<>();
    final AccessPolicy access = new RolePermissions();

    /** Starts as the front desk, who takes customers in. */
    Actor actor = FRONT_DESK;

    final CurrentActor session = () -> actor;
    final FindCustomersHandler find;
    final ListCustomersHandler list;
    final RegisterCustomerHandler register;
    final UpdateCustomerHandler update;
    final RegisterVehicleHandler registerVehicle;
    final ChangeVehicleHandler changeVehicle;
    final ListVehicleChoicesHandler vehicleChoices;
    final AddVehicleBrandHandler addVehicleBrand;

    CustomerTestWorkflow() {
        var vehicleChanges = new VehicleChanges(vehicleTypes, vehicleBrands, session, access, clock);
        var changes = new CustomerChanges(customers, session, access);
        customers.visitsFrom(visits);
        find = new FindCustomersHandler(customers, vehicles, visits, session, access);
        list = new ListCustomersHandler(customers, vehicles, visits, session, access);
        register = new RegisterCustomerHandler(customers, changes);
        update = new UpdateCustomerHandler(customers, changes);
        registerVehicle = new RegisterVehicleHandler(vehicles, customers, vehicleChanges);
        changeVehicle = new ChangeVehicleHandler(vehicles, vehicleChanges);
        vehicleChoices = new ListVehicleChoicesHandler(vehicleTypes, vehicleBrands, session, access);
        addVehicleBrand = new AddVehicleBrandHandler(vehicleBrands, session, access);
    }
}

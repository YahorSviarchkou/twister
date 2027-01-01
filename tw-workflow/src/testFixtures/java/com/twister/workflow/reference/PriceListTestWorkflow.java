package com.twister.workflow.reference;

import com.twister.domain.reference.ServiceType;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.dao.reference.InMemoryReferenceDao;
import com.twister.workflow.shared.CurrentActor;

/** The price list use cases wired by hand over an in-memory port, acting for the given session. */
public class PriceListTestWorkflow {

    public final InMemoryReferenceDao<ServiceType> serviceTypes = new InMemoryReferenceDao<>();

    public final ListServiceTypesHandler list;
    public final AddServiceTypeHandler add;
    public final ChangeServiceTypeHandler change;
    public final RetireServiceTypeHandler retire;

    public PriceListTestWorkflow(CurrentActor session) {
        var access = new RolePermissions();
        var changes = new PriceListChanges(serviceTypes, session, access);
        list = new ListServiceTypesHandler(serviceTypes, session, access);
        add = new AddServiceTypeHandler(serviceTypes, changes);
        change = new ChangeServiceTypeHandler(serviceTypes, changes);
        retire = new RetireServiceTypeHandler(serviceTypes, changes);
    }
}

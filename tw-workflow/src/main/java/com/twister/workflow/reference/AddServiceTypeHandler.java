package com.twister.workflow.reference;

import com.twister.domain.reference.ServiceType;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.UseCase;

@UseCase
public class AddServiceTypeHandler {

    private final ReferenceDao<ServiceType> serviceTypes;
    private final PriceListChanges changes;

    AddServiceTypeHandler(ReferenceDao<ServiceType> serviceTypes, PriceListChanges changes) {
        this.serviceTypes = serviceTypes;
        this.changes = changes;
    }

    /**
     * @return the id of the new service
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the price list
     * @throws com.twister.domain.shared.DomainException if the details are incomplete or the name is taken
     */
    public long handle(AddServiceType command) {
        changes.requireManager();
        ServiceType service =
                changes.checked(new ServiceType(), command.name(), command.description(), command.price());
        return serviceTypes.save(service).getId();
    }
}

package com.twister.workflow.reference;

import com.twister.domain.reference.ServiceType;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ChangeServiceTypeHandler {

    private final ReferenceDao<ServiceType> serviceTypes;
    private final PriceListChanges changes;

    ChangeServiceTypeHandler(ReferenceDao<ServiceType> serviceTypes, PriceListChanges changes) {
        this.serviceTypes = serviceTypes;
        this.changes = changes;
    }

    /**
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the price list
     * @throws NotFoundException if the service does not exist
     * @throws com.twister.workflow.shared.StaleDataException if the service has changed since the version given
     * @throws com.twister.domain.shared.DomainException if the details are incomplete or the name is taken
     */
    public void handle(ChangeServiceType command) {
        changes.requireManager();
        ServiceType stored = serviceTypes
                .findById(command.id())
                .orElseThrow(() -> new NotFoundException("serviceType", command.id()));
        serviceTypes.save(changes.checked(stored, command.name(), command.description(), command.price()).toBuilder()
                .version(command.version())
                .build());
    }
}

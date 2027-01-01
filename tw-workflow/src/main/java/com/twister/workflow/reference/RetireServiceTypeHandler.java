package com.twister.workflow.reference;

import com.twister.domain.reference.ServiceType;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;

@UseCase
public class RetireServiceTypeHandler {

    private final ReferenceDao<ServiceType> serviceTypes;
    private final PriceListChanges changes;

    RetireServiceTypeHandler(ReferenceDao<ServiceType> serviceTypes, PriceListChanges changes) {
        this.serviceTypes = serviceTypes;
        this.changes = changes;
    }

    /**
     * Doing it twice changes nothing.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the price list
     * @throws NotFoundException if the service does not exist
     */
    public void handle(RetireServiceType command) {
        changes.requireManager();
        ServiceType stored = serviceTypes
                .findById(command.id())
                .orElseThrow(() -> new NotFoundException("serviceType", command.id()));
        if (stored.isRetired() != command.retired()) {
            serviceTypes.save(stored.toBuilder().retired(command.retired()).build());
        }
    }
}

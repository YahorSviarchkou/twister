package com.twister.workflow.order;

import com.twister.domain.order.PartLine;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.reference.Spare;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.dao.reference.SpareDao;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Keeps what the workshop no longer offers out of new work: the picker may have been filled before the owner retired
 * the service or the spare. Work that is on an order already keeps it.
 */
@Component
public class OfferedWork {

    private final ReferenceDao<ServiceType> services;
    private final SpareDao spares;

    public OfferedWork(ReferenceDao<ServiceType> services, SpareDao spares) {
        this.services = services;
        this.spares = spares;
    }

    /** @throws DomainException if the service or one of the spares is no longer offered */
    void require(Long serviceTypeId, List<PartLine> parts) {
        if (serviceTypeId != null) {
            services.findById(serviceTypeId).filter(ServiceType::isRetired).ifPresent(service -> {
                throw new DomainException("serviceType.retired", service.getName());
            });
        }
        if (parts != null) {
            for (PartLine part : parts) {
                spares.findById(part.spareId()).filter(Spare::isRetired).ifPresent(spare -> {
                    throw new DomainException("spare.retired", spare.getName());
                });
            }
        }
    }
}

package com.twister.workflow.reference;

import com.twister.domain.access.Permission;
import com.twister.domain.reference.ServiceType;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.Names;
import com.twister.workflow.shared.UseCase;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ListServiceTypesHandler {

    private final ReferenceDao<ServiceType> serviceTypes;
    private final CurrentActor actor;
    private final AccessPolicy access;

    ListServiceTypesHandler(ReferenceDao<ServiceType> serviceTypes, CurrentActor actor, AccessPolicy access) {
        this.serviceTypes = serviceTypes;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @return the matching services by name
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view the price list
     */
    @Transactional(readOnly = true)
    public List<ServiceTypeRow> handle(ListServiceTypes query) {
        access.require(actor.current(), Permission.REFERENCES_VIEW);
        return serviceTypes.findAll().stream()
                .filter(service -> query.withRetired() || !service.isRetired())
                .filter(service -> Names.matches(query.query(), service.getName(), service.getDescription()))
                .map(ServiceTypeRow::of)
                .toList();
    }
}

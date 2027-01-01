package com.twister.workflow.reference;

import com.twister.domain.access.Permission;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.Names;
import com.twister.workflow.shared.Prices;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The steps adding and changing a service share: only someone with {@link Permission#REFERENCES_MANAGE} may do it,
 * and the details are checked the same way.
 */
@Component
class PriceListChanges {

    private final ReferenceDao<ServiceType> serviceTypes;
    private final CurrentActor actor;
    private final AccessPolicy access;

    PriceListChanges(ReferenceDao<ServiceType> serviceTypes, CurrentActor actor, AccessPolicy access) {
        this.serviceTypes = serviceTypes;
        this.actor = actor;
        this.access = access;
    }

    void requireManager() {
        access.require(actor.current(), Permission.REFERENCES_MANAGE);
    }

    /**
     * The service with these details over what {@code base} already keeps, trimmed, with a blank description as
     * {@code null}.
     *
     * @param base a new service or the stored one, whose id and audit stamps stay
     * @throws DomainException if the name or price is missing or another service has the same name in any case
     */
    ServiceType checked(ServiceType base, String name, String description, Money price) {
        String cleanName = Names.clean(name);
        if (cleanName == null) {
            throw new DomainException("serviceType.name.missing");
        }
        if (price == null) {
            throw new DomainException("serviceType.price.missing");
        }
        List<ServiceType> all = serviceTypes.findAll();
        if (Names.taken(all, ServiceType::getId, ServiceType::getName, cleanName, base.getId())) {
            List<ServiceType> retired =
                    all.stream().filter(ServiceType::isRetired).toList();
            throw new DomainException(
                    Names.taken(retired, ServiceType::getId, ServiceType::getName, cleanName, base.getId())
                            ? "serviceType.name.retired"
                            : "serviceType.name.taken",
                    cleanName);
        }
        return base.toBuilder()
                .name(cleanName)
                .description(Names.clean(description))
                .price(Prices.toDecimal(price.withinLimit()))
                .build();
    }
}

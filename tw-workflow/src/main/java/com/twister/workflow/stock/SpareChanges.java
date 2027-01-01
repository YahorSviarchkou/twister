package com.twister.workflow.stock;

import com.twister.domain.access.Permission;
import com.twister.domain.reference.Spare;
import com.twister.domain.reference.SpareBrand;
import com.twister.domain.reference.SpareType;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.payload.SpareFilter;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.Names;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.Prices;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The steps every change of the spares shares: only someone with {@link Permission#REFERENCES_MANAGE} may do it, and
 * a spare's details are checked the same way when it is added and changed.
 */
@Component
class SpareChanges {

    private final SpareDao spares;
    private final ReferenceDao<SpareType> types;
    private final ReferenceDao<SpareBrand> brands;
    private final CurrentActor actor;
    private final AccessPolicy access;

    SpareChanges(
            SpareDao spares,
            ReferenceDao<SpareType> types,
            ReferenceDao<SpareBrand> brands,
            CurrentActor actor,
            AccessPolicy access) {
        this.spares = spares;
        this.types = types;
        this.brands = brands;
        this.actor = actor;
        this.access = access;
    }

    void requireManager() {
        access.require(actor.current(), Permission.REFERENCES_MANAGE);
    }

    /**
     * The spare with these details over what {@code base} already keeps (model, SKU, country and the like), trimmed,
     * with a blank description as {@code null}.
     *
     * @param base a new spare or the stored one, whose id and audit stamps stay
     * @throws DomainException if the name or price is missing, the quantity is negative, another spare has the same
     *     name in any case, or the type or brand does not exist
     */
    Spare checked(Spare base, SpareDetails details) {
        String name = Names.clean(details.name());
        if (name == null) {
            throw new DomainException("spare.name.missing");
        }
        if (details.price() == null) {
            throw new DomainException("spare.price.missing");
        }
        if (details.stockQuantity() < 0) {
            throw new DomainException("spare.quantity.negative", details.stockQuantity());
        }
        List<Spare> all = spares.find(SpareFilter.builder().build());
        if (Names.taken(all, Spare::getId, Spare::getName, name, base.getId())) {
            List<Spare> retired = all.stream().filter(Spare::isRetired).toList();
            throw new DomainException(
                    Names.taken(retired, Spare::getId, Spare::getName, name, base.getId())
                            ? "spare.name.retired"
                            : "spare.name.taken",
                    name);
        }
        return base.toBuilder()
                .name(name)
                .type(type(details.typeId()))
                .brand(brand(details.brandId()))
                .description(Names.clean(details.description()))
                .price(Prices.toDecimal(details.price().withinLimit()))
                .warehouseQuantity(details.stockQuantity())
                .build();
    }

    private SpareType type(Long id) {
        return id == null ? null : types.findById(id).orElseThrow(() -> new NotFoundException("spareType", id));
    }

    private SpareBrand brand(Long id) {
        return id == null ? null : brands.findById(id).orElseThrow(() -> new NotFoundException("spareBrand", id));
    }

    /**
     * What the owner fills in for a spare, shared by {@link AddSpare} and {@link ChangeSpare}.
     *
     * @param typeId {@code null} for no type; the same for the brand
     */
    record SpareDetails(String name, Long typeId, Long brandId, String description, Money price, int stockQuantity) {}
}

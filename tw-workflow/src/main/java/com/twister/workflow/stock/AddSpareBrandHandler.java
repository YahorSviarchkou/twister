package com.twister.workflow.stock;

import com.twister.domain.reference.SpareBrand;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.Names;
import com.twister.workflow.shared.UseCase;

@UseCase
public class AddSpareBrandHandler {

    private final ReferenceDao<SpareBrand> brands;
    private final SpareChanges changes;

    AddSpareBrandHandler(ReferenceDao<SpareBrand> brands, SpareChanges changes) {
        this.brands = brands;
        this.changes = changes;
    }

    /**
     * @return the new brand
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the spares
     * @throws DomainException if the name is missing or taken
     */
    public SpareChoice handle(AddSpareBrand command) {
        changes.requireManager();
        String name = Names.clean(command.name());
        if (name == null) {
            throw new DomainException("spareBrand.name.missing");
        }
        if (Names.taken(brands.findAll(), SpareBrand::getId, SpareBrand::getName, name, null)) {
            throw new DomainException("spareBrand.name.taken", name);
        }
        return SpareChoice.of(brands.save(SpareBrand.builder().name(name).build()));
    }
}

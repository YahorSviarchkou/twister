package com.twister.workflow.stock;

import com.twister.domain.reference.SpareType;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.Names;
import com.twister.workflow.shared.UseCase;

@UseCase
public class AddSpareTypeHandler {

    private final ReferenceDao<SpareType> types;
    private final SpareChanges changes;

    AddSpareTypeHandler(ReferenceDao<SpareType> types, SpareChanges changes) {
        this.types = types;
        this.changes = changes;
    }

    /**
     * @return the new type
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not change the spares
     * @throws DomainException if the name is missing or taken
     */
    public SpareChoice handle(AddSpareType command) {
        changes.requireManager();
        String name = Names.clean(command.name());
        if (name == null) {
            throw new DomainException("spareType.name.missing");
        }
        if (Names.taken(types.findAll(), SpareType::getId, SpareType::getName, name, null)) {
            throw new DomainException("spareType.name.taken", name);
        }
        return SpareChoice.of(types.save(SpareType.builder().name(name).build()));
    }
}

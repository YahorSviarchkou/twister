package com.twister.workflow.stock;

import com.twister.domain.access.Permission;
import com.twister.domain.reference.SpareBrand;
import com.twister.domain.reference.SpareType;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ListSpareChoicesHandler {

    private final ReferenceDao<SpareType> types;
    private final ReferenceDao<SpareBrand> brands;
    private final CurrentActor actor;
    private final AccessPolicy access;

    ListSpareChoicesHandler(
            ReferenceDao<SpareType> types, ReferenceDao<SpareBrand> brands, CurrentActor actor, AccessPolicy access) {
        this.types = types;
        this.brands = brands;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @return types and brands, each by name
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view the spares
     */
    @Transactional(readOnly = true)
    public SpareChoices handle(ListSpareChoices query) {
        access.require(actor.current(), Permission.REFERENCES_VIEW);
        return new SpareChoices(
                types.findAll().stream().map(SpareChoice::of).toList(),
                brands.findAll().stream().map(SpareChoice::of).toList());
    }
}

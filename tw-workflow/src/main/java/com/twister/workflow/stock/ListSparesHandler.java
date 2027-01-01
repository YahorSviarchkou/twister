package com.twister.workflow.stock;

import com.twister.domain.access.Permission;
import com.twister.domain.reference.Reference;
import com.twister.payload.SpareFilter;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.Names;
import com.twister.workflow.shared.UseCase;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ListSparesHandler {

    private final SpareDao spares;
    private final CurrentActor actor;
    private final AccessPolicy access;

    ListSparesHandler(SpareDao spares, CurrentActor actor, AccessPolicy access) {
        this.spares = spares;
        this.actor = actor;
        this.access = access;
    }

    /**
     * @return the matching spares by name
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view the spares
     */
    @Transactional(readOnly = true)
    public List<SpareRow> handle(ListSpares query) {
        access.require(actor.current(), Permission.REFERENCES_VIEW);
        return spares.find(SpareFilter.builder().build()).stream()
                .filter(spare -> query.withRetired() || !spare.isRetired())
                .filter(spare -> Names.matches(
                        query.query(),
                        spare.getName(),
                        nameOf(spare.getType()),
                        nameOf(spare.getBrand()),
                        spare.getModel(),
                        spare.getSku()))
                .map(SpareRow::of)
                .toList();
    }

    private static String nameOf(Reference reference) {
        return reference == null ? null : reference.getName();
    }
}

package com.twister.workflow.stock;

import com.twister.domain.reference.SpareBrand;
import com.twister.domain.reference.SpareType;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.dao.reference.InMemoryReferenceDao;
import com.twister.workflow.dao.reference.InMemorySpareDao;
import com.twister.workflow.shared.CurrentActor;

/** The spare use cases wired by hand over in-memory ports, acting for the given session. */
public class StockTestWorkflow {

    public final InMemorySpareDao spares = new InMemorySpareDao();
    public final InMemoryReferenceDao<SpareType> types = new InMemoryReferenceDao<>();
    public final InMemoryReferenceDao<SpareBrand> brands = new InMemoryReferenceDao<>();

    public final ListSparesHandler list;
    public final ListSpareChoicesHandler choices;
    public final AddSpareHandler add;
    public final ChangeSpareHandler change;
    public final RetireSpareHandler retire;
    public final AddSpareTypeHandler addType;
    public final AddSpareBrandHandler addBrand;

    public StockTestWorkflow(CurrentActor session) {
        var access = new RolePermissions();
        var changes = new SpareChanges(spares, types, brands, session, access);
        list = new ListSparesHandler(spares, session, access);
        choices = new ListSpareChoicesHandler(types, brands, session, access);
        add = new AddSpareHandler(spares, changes);
        change = new ChangeSpareHandler(spares, changes);
        retire = new RetireSpareHandler(spares, changes);
        addType = new AddSpareTypeHandler(types, changes);
        addBrand = new AddSpareBrandHandler(brands, changes);
    }
}

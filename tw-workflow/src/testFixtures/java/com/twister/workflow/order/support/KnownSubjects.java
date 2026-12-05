package com.twister.workflow.order.support;

import com.twister.domain.order.SubjectId;
import com.twister.workflow.order.OrderSubjects;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Subjects the order scenarios may open orders for, without the vehicle package behind them. */
public class KnownSubjects implements OrderSubjects {

    private final Set<SubjectId> known = new HashSet<>();

    /** Registers a new subject and returns its id. */
    public SubjectId register() {
        var id = new SubjectId(UUID.randomUUID());
        known.add(id);
        return id;
    }

    @Override
    public boolean exists(SubjectId id) {
        return known.contains(id);
    }
}

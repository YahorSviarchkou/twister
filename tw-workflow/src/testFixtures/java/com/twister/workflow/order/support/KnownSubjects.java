package com.twister.workflow.order.support;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.SubjectId;
import com.twister.workflow.order.OrderSubjects;
import com.twister.workflow.order.SubjectNames;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Subjects the order scenarios may open orders for, with their names, without the vehicle package behind them. A
 * subject registered without an owner belongs to every customer, for scenarios that are not about the owner.
 */
public class KnownSubjects implements OrderSubjects, SubjectNames {

    private final Map<SubjectId, String> known = new HashMap<>();
    private final Map<SubjectId, CustomerId> owners = new HashMap<>();

    /** Registers a new subject and returns its id. */
    public SubjectId register() {
        return register("Subject " + (known.size() + 1));
    }

    /** Registers a new subject with this name and returns its id. */
    public SubjectId register(String name) {
        var id = new SubjectId(UUID.randomUUID());
        known.put(id, name);
        return id;
    }

    /** Registers a customer's subject another fake knows, for example a vehicle, under its id. */
    public void register(SubjectId id, String name, CustomerId owner) {
        known.put(id, name);
        owners.put(id, owner);
    }

    @Override
    public boolean exists(SubjectId id) {
        return known.containsKey(id);
    }

    @Override
    public boolean belongsTo(SubjectId id, CustomerId customer) {
        return known.containsKey(id) && owners.getOrDefault(id, customer).equals(customer);
    }

    @Override
    public Map<SubjectId, String> namesOf(Collection<SubjectId> subjects) {
        return subjects.stream().distinct().filter(known::containsKey).collect(Collectors.toMap(id -> id, known::get));
    }
}

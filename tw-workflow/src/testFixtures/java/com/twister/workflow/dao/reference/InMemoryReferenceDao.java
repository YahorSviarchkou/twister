package com.twister.workflow.dao.reference;

import com.twister.domain.reference.Reference;
import com.twister.domain.reference.ServiceType;
import com.twister.workflow.shared.StaleDataException;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/** References of one kind by id, numbered from 1 and sorted by name like the SQLite adapter does. */
public class InMemoryReferenceDao<T extends Reference> implements ReferenceDao<T> {

    private final TreeMap<Long, T> stored = new TreeMap<>();
    private long lastId;

    @Override
    public Optional<T> findById(Long id) {
        return Optional.ofNullable(stored.get(id)).map(Stored::copy);
    }

    @Override
    public List<T> findAll() {
        return stored.values().stream()
                .sorted(Comparator.comparing(Reference::getName))
                .map(Stored::copy)
                .toList();
    }

    /** Numbers a new reference, as the database would; the one given stays as it is. */
    @Override
    public T save(T reference) {
        Stored.requireUnique(
                stored.values().stream()
                        .anyMatch(other -> other.getName().equals(reference.getName())
                                && !other.getId().equals(reference.getId())),
                reference.getName());
        T row = Stored.copy(reference);
        if (row.getId() == null) {
            row.setId(++lastId);
        }
        if (row instanceof ServiceType service) {
            countTheChange(service, (ServiceType) stored.get(row.getId()));
        }
        stored.put(row.getId(), row);
        return Stored.copy(row);
    }

    // Like the SQLite adapter, only a real change counts.
    private static void countTheChange(ServiceType row, ServiceType before) {
        if (before == null) {
            return;
        }
        if (row.getVersion() != before.getVersion()) {
            throw new StaleDataException("serviceType", row.getId());
        }
        if (!row.equals(before)) {
            row.setVersion(before.getVersion() + 1);
        }
    }

    public int count() {
        return stored.size();
    }
}

package com.twister.workflow.dao.reference;

import com.twister.domain.reference.Reference;
import com.twister.workflow.shared.TextFolding;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** References of one kind by id, numbered from 1 and sorted by name like the SQLite adapter does. */
public class InMemoryReferenceDao<T extends Reference> implements ReferenceDao<T> {

    private final TreeMap<Long, T> stored = new TreeMap<>();
    private long lastId;

    @Override
    public Optional<T> findById(Long id) {
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public Optional<T> findByName(String name) {
        return stored.values().stream()
                .filter(item -> name.equals(item.getName()))
                .findFirst();
    }

    @Override
    public List<T> findByNameContaining(String part) {
        String folded = TextFolding.fold(Objects.requireNonNull(part));
        return byName().stream()
                .filter(item -> TextFolding.fold(item.getName()).contains(folded))
                .toList();
    }

    @Override
    public List<T> findAll() {
        return byName();
    }

    @Override
    public List<T> findByIdIn(Set<Long> ids) {
        return byName().stream().filter(item -> ids.contains(item.getId())).toList();
    }

    /** Numbers a new reference, as the database would, and keeps it. */
    @Override
    public T save(T reference) {
        if (reference.getId() == null) {
            reference.setId(++lastId);
        }
        stored.put(reference.getId(), reference);
        return reference;
    }

    @Override
    public void deleteById(Long id) {
        stored.remove(id);
    }

    public int count() {
        return stored.size();
    }

    private List<T> byName() {
        return stored.values().stream()
                .sorted(Comparator.comparing(Reference::getName))
                .toList();
    }
}

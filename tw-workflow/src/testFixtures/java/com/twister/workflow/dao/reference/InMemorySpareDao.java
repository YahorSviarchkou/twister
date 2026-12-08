package com.twister.workflow.dao.reference;

import com.twister.domain.reference.Reference;
import com.twister.domain.reference.Spare;
import com.twister.payload.SpareFilter;
import com.twister.workflow.shared.TextFolding;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/** Spares by id, numbered from 1 and filtered and sorted by name like the SQLite adapter does. */
public class InMemorySpareDao implements SpareDao {

    private final TreeMap<Long, Spare> stored = new TreeMap<>();
    private long lastId;

    @Override
    public Optional<Spare> findById(Long id) {
        return Optional.ofNullable(stored.get(id));
    }

    @Override
    public Optional<Spare> findByName(String name) {
        return stored.values().stream()
                .filter(spare -> name.equals(spare.getName()))
                .findFirst();
    }

    @Override
    public List<Spare> findByIdIn(Set<Long> ids) {
        return find(SpareFilter.builder().build()).stream()
                .filter(spare -> ids.contains(spare.getId()))
                .toList();
    }

    @Override
    public List<Spare> find(SpareFilter filter) {
        return stored.values().stream()
                .filter(spare -> contains(spare.getName(), filter.name()))
                .filter(spare -> contains(spare.getModel(), filter.model()))
                .filter(spare -> contains(spare.getMaterial(), filter.material()))
                .filter(spare -> hasId(spare.getBrand(), filter.brandId()))
                .filter(spare -> hasId(spare.getType(), filter.spareTypeId()))
                .filter(spare -> hasId(spare.getCountry(), filter.countryId()))
                .filter(spare ->
                        filter.issueYear() == null || filter.issueYear().equals(spare.getIssueYear()))
                .sorted(Comparator.comparing(Spare::getName))
                .toList();
    }

    /** Numbers a new spare, as the database would, and keeps it. */
    @Override
    public Spare save(Spare spare) {
        if (spare.getId() == null) {
            spare.setId(++lastId);
        }
        stored.put(spare.getId(), spare);
        return spare;
    }

    public int count() {
        return stored.size();
    }

    private static boolean contains(String text, String part) {
        return part == null || (text != null && TextFolding.fold(text).contains(TextFolding.fold(part)));
    }

    private static boolean hasId(Reference reference, Long id) {
        return id == null || (reference != null && Objects.equals(reference.getId(), id));
    }
}

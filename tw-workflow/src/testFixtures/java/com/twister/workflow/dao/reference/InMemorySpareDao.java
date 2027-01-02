package com.twister.workflow.dao.reference;

import com.twister.domain.reference.Reference;
import com.twister.domain.reference.Spare;
import com.twister.payload.SpareFilter;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.shared.TextFolding;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** Spares by id, numbered from 1 and filtered and sorted by name like the SQLite adapter does. */
public class InMemorySpareDao implements SpareDao {

    private final TreeMap<Long, Spare> stored = new TreeMap<>();
    private long lastId;

    @Override
    public Optional<Spare> findById(Long id) {
        return Optional.ofNullable(stored.get(id)).map(Stored::copy);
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
                .map(Stored::copy)
                .toList();
    }

    /** Numbers a new spare, as the database would; the one given stays as it is. */
    @Override
    public Spare save(Spare spare) {
        Stored.requireUnique(
                stored.values().stream()
                        .anyMatch(other -> other.getName().equals(spare.getName())
                                && !other.getId().equals(spare.getId())),
                spare.getName());
        Spare row = Stored.copy(spare);
        if (row.getId() == null) {
            row.setId(++lastId);
        }
        countTheChange(row, stored.get(row.getId()));
        stored.put(row.getId(), row);
        return Stored.copy(row);
    }

    // Like the SQLite adapter, only a real change counts, and the stock is none.
    private static void countTheChange(Spare row, Spare before) {
        if (before == null) {
            return;
        }
        if (row.getVersion() != before.getVersion()) {
            throw new StaleDataException("spare", row.getId());
        }
        Spare sameStock =
                before.toBuilder().warehouseQuantity(row.getWarehouseQuantity()).build();
        if (!row.equals(sameStock)) {
            row.setVersion(before.getVersion() + 1);
        }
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

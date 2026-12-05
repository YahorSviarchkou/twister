package com.twister.workflow.dao.reference;

import com.twister.domain.reference.Spare;
import com.twister.payload.SpareFilter;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface SpareDao {

    Optional<Spare> findById(Long id);

    Optional<Spare> findByName(String name);

    List<Spare> findByIdIn(Set<Long> ids);

    /** Spares matching every field of the filter that is set, sorted by name; an empty filter matches all. */
    List<Spare> find(SpareFilter filter);

    Spare save(Spare spare);
}

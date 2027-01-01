package com.twister.workflow.dao.reference;

import com.twister.domain.reference.Spare;
import com.twister.payload.SpareFilter;
import java.util.List;
import java.util.Optional;

public interface SpareDao {

    Optional<Spare> findById(Long id);

    /** Spares matching every field of the filter that is set, sorted by name; an empty filter matches all. */
    List<Spare> find(SpareFilter filter);

    /** Creates or updates the spare and returns it as stored; a new one gets its id. */
    Spare save(Spare spare);
}

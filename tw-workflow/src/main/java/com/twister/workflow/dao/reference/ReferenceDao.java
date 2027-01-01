package com.twister.workflow.dao.reference;

import java.util.List;
import java.util.Optional;

public interface ReferenceDao<T> {

    Optional<T> findById(Long id);

    /** All references, sorted by name. */
    List<T> findAll();

    /** Creates or updates the reference and returns it as stored; a new one gets its id. */
    T save(T reference);
}

package com.twister.workflow.dao.reference;

import java.util.List;
import java.util.Optional;

public interface ReferenceDao<T> {

    Optional<T> findById(Long id);

    /** All references, sorted by name. */
    List<T> findAll();

    /**
     * Creates or updates the reference and returns it as stored; a new one gets its id.
     *
     * @throws com.twister.workflow.shared.StaleDataException if the reference has changed since this copy was read; of the kinds
     *     stored here only services have a version to tell by
     */
    T save(T reference);
}

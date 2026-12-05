package com.twister.workflow.dao.reference;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ReferenceDao<T> {

    Optional<T> findById(Long id);

    Optional<T> findByName(String name);

    /** References whose name contains {@code part}, ignoring case, sorted by name. */
    List<T> findByNameContaining(String part);

    /** All references, sorted by name. */
    List<T> findAll();

    List<T> findByIdIn(Set<Long> ids);

    T save(T reference);

    void deleteById(Long id);
}

package com.twister.persistence.repository.reference;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.NoRepositoryBean;

/** Searches by part of the name go through {@code ReferenceSpecification}, as SQLite folds only ASCII letters. */
@NoRepositoryBean
public interface ReferenceRepository<T> extends JpaRepository<T, Long>, JpaSpecificationExecutor<T> {}

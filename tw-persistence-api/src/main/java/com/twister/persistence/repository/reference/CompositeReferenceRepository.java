package com.twister.persistence.repository.reference;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.NoRepositoryBean;

@NoRepositoryBean
public interface CompositeReferenceRepository<T> extends JpaRepository<T, Long>, JpaSpecificationExecutor<T> {}

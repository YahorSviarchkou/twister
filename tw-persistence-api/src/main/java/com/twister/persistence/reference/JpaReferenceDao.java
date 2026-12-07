package com.twister.persistence.reference;

import com.twister.domain.reference.Reference;
import com.twister.persistence.entity.reference.ReferenceEntity;
import com.twister.persistence.mapper.RepositoryMapper;
import com.twister.persistence.repository.reference.ReferenceRepository;
import com.twister.persistence.repository.specification.ReferenceSpecification;
import com.twister.workflow.dao.reference.ReferenceDao;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link ReferenceDao} for one kind of reference data, such as countries or vehicle types. One bean per kind, each
 * declared with its domain type, so that every reference service gets its own.
 *
 * @param <D> the domain type
 * @param <E> the entity it is stored as
 */
public class JpaReferenceDao<D extends Reference, E extends ReferenceEntity> implements ReferenceDao<D> {

    private static final Sort BY_NAME = Sort.by("name");

    private final ReferenceRepository<E> repository;
    private final RepositoryMapper<E, D> mapper;

    public JpaReferenceDao(ReferenceRepository<E> repository, RepositoryMapper<E, D> mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<D> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<D> findByName(String name) {
        return repository.findByName(name).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<D> findByNameContaining(String part) {
        return mapper.toDomains(repository.findAll(ReferenceSpecification.<E>nameContains(part), BY_NAME));
    }

    @Override
    @Transactional(readOnly = true)
    public List<D> findAll() {
        return mapper.toDomains(repository.findAll(BY_NAME));
    }

    @Override
    @Transactional(readOnly = true)
    public List<D> findByIdIn(Set<Long> ids) {
        return mapper.toDomains(repository.findByIdIn(ids));
    }

    @Override
    @Transactional
    public D save(D reference) {
        return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(reference)));
    }

    @Override
    @Transactional
    public void deleteById(Long id) {
        repository.deleteById(id);
    }
}

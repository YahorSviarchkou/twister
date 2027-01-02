package com.twister.persistence.reference;

import com.twister.domain.reference.Reference;
import com.twister.persistence.entity.reference.ReferenceEntity;
import com.twister.persistence.mapper.RepositoryMapper;
import com.twister.persistence.repository.reference.ReferenceRepository;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.shared.StaleDataException;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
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

    private final String kind;
    private final ReferenceRepository<E> repository;
    private final RepositoryMapper<E, D> mapper;

    /** @param kind names the reference in {@link StaleDataException}, for example {@code serviceType} */
    public JpaReferenceDao(String kind, ReferenceRepository<E> repository, RepositoryMapper<E, D> mapper) {
        this.kind = kind;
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
    public List<D> findAll() {
        return mapper.toDomains(repository.findAll(BY_NAME));
    }

    @Override
    @Transactional
    public D save(D reference) {
        try {
            return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(reference)));
        } catch (OptimisticLockingFailureException e) {
            throw new StaleDataException(kind, reference.getId());
        }
    }
}

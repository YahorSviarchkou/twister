package com.twister.persistence.reference;

import com.twister.domain.reference.Spare;
import com.twister.payload.SpareFilter;
import com.twister.persistence.mapper.reference.SpareRepositoryMapper;
import com.twister.persistence.repository.reference.SpareRepository;
import com.twister.persistence.repository.specification.SpareSpecification;
import com.twister.workflow.dao.reference.SpareDao;
import com.twister.workflow.shared.StaleDataException;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/** {@link SpareDao} on the {@code spares} table. */
public class JpaSpareDao implements SpareDao {

    private static final Sort BY_NAME = Sort.by("name");

    private final SpareRepository repository;
    private final SpareRepositoryMapper mapper;

    public JpaSpareDao(SpareRepository repository, SpareRepositoryMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Spare> findById(Long id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Spare> find(SpareFilter filter) {
        return mapper.toDomains(repository.findAll(SpareSpecification.search(filter), BY_NAME));
    }

    @Override
    @Transactional
    public Spare save(Spare spare) {
        try {
            return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(spare)));
        } catch (OptimisticLockingFailureException e) {
            throw new StaleDataException("spare", spare.getId());
        }
    }
}

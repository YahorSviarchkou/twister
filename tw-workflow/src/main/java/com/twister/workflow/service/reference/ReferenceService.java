package com.twister.workflow.service.reference;

import com.twister.domain.reference.Reference;
import com.twister.workflow.dao.reference.ReferenceDao;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;

@Slf4j
public abstract class ReferenceService<T extends Reference> {

    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    @Autowired
    protected ReferenceDao<T> referenceDao;

    protected abstract Class<T> getReferenceClass();

    public T getById(Long id) {
        return referenceDao
                .findById(id)
                .orElseThrow(() ->
                        new NoSuchElementException("%s not found by id: %s".formatted(getReferenceClassName(), id)));
    }

    public T getByName(String name) {
        return referenceDao
                .findByName(name.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new NoSuchElementException(
                        "%s not found by name: %s".formatted(getReferenceClassName(), name)));
    }

    public List<T> getAllContainingName(String name) {
        return referenceDao.findByNameContaining(name);
    }

    public List<T> getAll() {
        return referenceDao.findAll();
    }

    public List<T> getAllByIds(Set<Long> ids) {
        List<T> refs = referenceDao.findByIdIn(ids);
        if (refs.isEmpty()) {
            throw new NoSuchElementException("No reference found for ids: " + ids);
        }

        if (refs.size() != ids.size()) {
            List<Long> actualIds = refs.stream().map(Reference::getId).collect(Collectors.toList());
            actualIds.removeAll(ids);
            log.warn("No reference found for ids: {}", actualIds);
        }

        return refs;
    }

    public T create(T reference) {
        if (reference == null
                || reference.getName() == null
                || reference.getName().isBlank()) {
            throw new IllegalArgumentException("%s name must be exist".formatted(getReferenceClassName()));
        }

        log.info("Creating {}: {}", getReferenceClassName(), reference.getName());

        // TODO(discuss): looks up the name as typed but stores it upper-cased, so the same name in another case
        // is not caught as a duplicate.
        Optional<T> existingReference = referenceDao.findByName(reference.getName());
        if (existingReference.isPresent()) {
            throw new IllegalArgumentException(
                    "%s with name: %s, already exists".formatted(getReferenceClassName(), reference.getName()));
        }

        reference.setId(null);
        reference.setName(reference.getName().toUpperCase(Locale.ROOT));
        T savedRefence = referenceDao.save(reference);
        log.info("{}: {}, saved with id: {}", getReferenceClassName(), savedRefence.getName(), savedRefence.getId());
        return savedRefence;
    }

    private String getReferenceClassName() {
        return getReferenceClass().getSimpleName();
    }
}

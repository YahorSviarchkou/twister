package com.twister.persistence.repository.reference;

import com.twister.persistence.entity.reference.SpareEntity;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public interface SpareRepository extends CompositeReferenceRepository<SpareEntity> {

    Optional<SpareEntity> findByName(String name);
}

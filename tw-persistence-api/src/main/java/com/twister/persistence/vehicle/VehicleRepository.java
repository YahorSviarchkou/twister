package com.twister.persistence.repository.reference;

import com.twister.persistence.entity.reference.TransportEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface TransportRepository
        extends JpaRepository<TransportEntity, UUID>, JpaSpecificationExecutor<TransportEntity> {

    Optional<TransportEntity> findByName(String name);
}

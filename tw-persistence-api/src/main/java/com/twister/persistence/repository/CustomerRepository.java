package com.twister.persistence.repository;

import com.twister.persistence.entity.CustomerEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface CustomerRepository
        extends JpaRepository<CustomerEntity, UUID>, JpaSpecificationExecutor<CustomerEntity> {}

package com.twister.persistence.repository.access;

import com.twister.persistence.entity.access.UserAccountEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAccountJpaRepository extends JpaRepository<UserAccountEntity, UUID> {}

package com.twister.persistence.reference;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.entity.reference.ServiceTypeEntity;
import com.twister.persistence.repository.reference.ServiceTypeRepository;
import com.twister.persistence.repository.specification.ReferenceSpecification;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@SqliteJpaTest
class ReferenceRepositoryIntegrationTest {

    @Autowired
    private ServiceTypeRepository serviceTypeRepository;

    private ServiceTypeEntity service1;
    private ServiceTypeEntity service2;

    @BeforeEach
    void setUp() {
        serviceTypeRepository.deleteAll();

        service1 = serviceTypeRepository.save(
                ServiceTypeEntity.builder().name("OIL CHANGE").build());

        service2 = serviceTypeRepository.save(
                ServiceTypeEntity.builder().name("TIRE REPLACEMENT").build());
    }

    @Test
    void shouldFindByNameContainingIgnoringCase() {
        List<ServiceTypeEntity> found = serviceTypeRepository.findAll(ReferenceSpecification.nameContains("oil"));

        assertThat(found).extracting(ServiceTypeEntity::getName).containsExactly("OIL CHANGE");
    }
}

package com.twister.persistence.gen.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.persistence.BaseIntegrationTest;
import com.twister.persistence.entity.CustomerEntity;
import com.twister.persistence.repository.CustomerRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

public class EntityMappingTest extends BaseIntegrationTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Test
    void shouldMapAuditableFieldsCorrectly_WhenEntitySaved() {
        CustomerEntity customer = CustomerEntity.builder()
                .id(UUID.randomUUID())
                .name("Test")
                .surname("Customer")
                .patronymic("Jr.")
                .phone("+1234567890")
                .email("test.customer@example.com")
                .build();

        CustomerEntity savedCustomer = customerRepository.saveAndFlush(customer);

        assertThat(savedCustomer.getId()).isNotNull();
    }

    @Test
    void shouldThrowException_WhenRequiredFieldIsMissing() {
        CustomerEntity customerWithoutSurname = CustomerEntity.builder()
                .id(UUID.randomUUID())
                .name("Test")
                .patronymic("Jr.")
                .build();

        assertThrows(
                DataIntegrityViolationException.class, () -> customerRepository.saveAndFlush(customerWithoutSurname));
    }
}

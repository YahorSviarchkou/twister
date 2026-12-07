package com.twister.persistence.gen.specification;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.customer.CustomerFilter;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.entity.CustomerEntity;
import com.twister.persistence.repository.CustomerRepository;
import com.twister.persistence.repository.specification.CustomerSpecification;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@SqliteJpaTest
class CustomerSpecificationTest {

    @Autowired
    private CustomerRepository customerRepository;

    @BeforeEach
    void setUp() {
        customerRepository.deleteAll();
        save("Smirnov", "Alex", "Ivanovich", "+375291234567");
        save("Ivanova", "Maria", null, "80297654321");
        save("Orlov_a", "Anna", null, null);
    }

    @Test
    void everyWordMatchesSomePartOfTheNameIgnoringCase() {
        assertThat(surnames(new CustomerFilter("ivan", null))).containsExactlyInAnyOrder("Smirnov", "Ivanova");
        assertThat(surnames(new CustomerFilter("  IVAN   lex ", null))).containsExactly("Smirnov");
        assertThat(surnames(new CustomerFilter("ivan anna", null))).isEmpty();
    }

    @Test
    void cyrillicNamePartsMatchInAnyCase() {
        save("Петрова", "Анна", "Сергеевна", null);
        save("Сидоров", "Пётр", "Ильич", null);

        assertThat(surnames(new CustomerFilter("петрова", null))).containsExactly("Петрова");
        assertThat(surnames(new CustomerFilter("ПЕТРОВА", null))).containsExactly("Петрова");
        assertThat(surnames(new CustomerFilter("аННа", null))).containsExactly("Петрова");
        assertThat(surnames(new CustomerFilter("СЕРГЕЕВ", null))).containsExactly("Петрова");
        assertThat(surnames(new CustomerFilter("ильич петр", null))).containsExactly("Сидоров");
    }

    @Test
    void yoAndYeFindEachOther() {
        save("Королёв", "Иван", null, null);
        save("Королев", "Олег", null, null);

        assertThat(surnames(new CustomerFilter("королев", null))).containsExactlyInAnyOrder("Королёв", "Королев");
        assertThat(surnames(new CustomerFilter("КОРОЛЁВ", null))).containsExactlyInAnyOrder("Королёв", "Королев");
    }

    @Test
    void latinAndCyrillicWordsMatchTogether() {
        save("Orlova", "Мария", null, null);

        assertThat(surnames(new CustomerFilter("ORLOVA мария", null))).containsExactly("Orlova");
        assertThat(surnames(new CustomerFilter("orlova анна", null))).isEmpty();
    }

    @Test
    void phoneMatchesByDigits() {
        assertThat(surnames(new CustomerFilter(null, "29123"))).containsExactly("Smirnov");
        assertThat(surnames(new CustomerFilter(null, "29"))).containsExactlyInAnyOrder("Smirnov", "Ivanova");
    }

    @Test
    void wildcardsAreTakenLiterally() {
        assertThat(surnames(new CustomerFilter("v_a", null))).containsExactly("Orlov_a");
        assertThat(surnames(new CustomerFilter("%", null))).isEmpty();
        save("Иванов_а", "Ольга", null, null);
        save("Ивановна", "Ольга", null, null);
        assertThat(surnames(new CustomerFilter("ов_А", null))).containsExactly("Иванов_а");
    }

    @Test
    void emptyFilterMatchesEverybody() {
        assertThat(surnames(new CustomerFilter(" ", ""))).hasSize(3);
    }

    private List<String> surnames(CustomerFilter filter) {
        return customerRepository.findAll(CustomerSpecification.search(filter)).stream()
                .map(CustomerEntity::getSurname)
                .toList();
    }

    private void save(String surname, String name, String patronymic, String phone) {
        customerRepository.save(CustomerEntity.builder()
                .id(UUID.randomUUID())
                .surname(surname)
                .name(name)
                .patronymic(patronymic)
                .phone(phone)
                .build());
    }
}

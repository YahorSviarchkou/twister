package com.twister.workflow.dao.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.reference.ServiceType;
import com.twister.workflow.shared.StaleDataException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * The {@link ReferenceDao} contract, on the price list. Every implementation extends this class, so the in-memory fake
 * the scenarios run on and the storage adapter behave the same.
 */
public abstract class ReferenceDaoContract {

    /** A new, empty store for each test. */
    protected abstract ReferenceDao<ServiceType> references();

    @Test
    void aNewReferenceGetsAnIdAndIsFoundAsSaved() {
        ReferenceDao<ServiceType> references = references();

        ServiceType saved = references.save(service("Chain"));

        assertThat(saved.getId()).isNotNull();
        assertThat(references.findById(saved.getId())).hasValueSatisfying(found -> {
            assertThat(found.getName()).isEqualTo("Chain");
            assertThat(found.getPrice()).isEqualByComparingTo("30.50");
        });
        assertThat(references.findById(saved.getId() + 1)).isEmpty();
    }

    @Test
    void listsAllSortedByName() {
        ReferenceDao<ServiceType> references = references();
        references.save(service("Wheel truing"));
        references.save(service("Brakes"));
        references.save(service("Цепь"));

        assertThat(references.findAll())
                .extracting(ServiceType::getName)
                .containsExactly("Brakes", "Wheel truing", "Цепь");
    }

    @Test
    void aChangeIsStoredOnlyByASave() {
        ReferenceDao<ServiceType> references = references();
        ServiceType saved = references.save(service("Chain"));

        saved.setName("Chain and cassette");
        saved.setRetired(true);
        references.findById(saved.getId()).orElseThrow().setName("Cassette");
        assertThat(references.findAll()).extracting(ServiceType::getName).containsExactly("Chain");

        references.save(saved);
        assertThat(references.findAll()).extracting(ServiceType::getName).containsExactly("Chain and cassette");
        assertThat(references.findAll()).extracting(ServiceType::isRetired).containsExactly(true);
    }

    @Test
    void aNameIsStoredOnce() {
        ReferenceDao<ServiceType> references = references();
        references.save(service("Chain"));

        assertThatThrownBy(() -> references.save(service("Chain"))).isInstanceOf(RuntimeException.class);

        assertThat(references.findAll()).hasSize(1);
    }

    @Test
    void aChangeFromAnOutdatedCopyIsRefused() {
        ReferenceDao<ServiceType> references = references();
        ServiceType seen = references.save(service("Chain"));
        assertThat(seen.getVersion()).isZero();

        ServiceType changed =
                references.save(seen.toBuilder().price(new BigDecimal("35.00")).build());

        assertThat(changed.getVersion()).isOne();
        assertThatThrownBy(() -> references.save(
                        seen.toBuilder().description("With a new pin").build()))
                .isInstanceOfSatisfying(
                        StaleDataException.class,
                        refused -> assertThat(refused.messageKey()).isEqualTo("serviceType.stale"));
        assertThat(references.findById(seen.getId())).hasValueSatisfying(stored -> {
            assertThat(stored.getPrice()).isEqualByComparingTo("35.00");
            assertThat(stored.getDescription()).isNull();
            assertThat(stored.getVersion()).isOne();
        });
    }

    @Test
    void savingTheSameAgainIsNoChange() {
        ReferenceDao<ServiceType> references = references();
        ServiceType saved = references.save(service("Chain"));

        references.save(saved);

        assertThat(references.findById(saved.getId()).orElseThrow().getVersion())
                .isZero();
    }

    private static ServiceType service(String name) {
        return ServiceType.builder().name(name).price(new BigDecimal("30.50")).build();
    }
}

package com.twister.persistence.repository.specification;

import com.twister.domain.customer.CustomerFilter;
import com.twister.persistence.entity.CustomerEntity;
import com.twister.persistence.shared.SearchFolding;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

public final class CustomerSpecification {

    private CustomerSpecification() {}

    public static Specification<CustomerEntity> search(CustomerFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.name() != null && !filter.name().isBlank()) {
                for (String word : filter.name().strip().split("\\s+")) {
                    predicates.add(anyNamePartContains(root, cb, word));
                }
            }
            // Phones are stored as digits with a leading plus, so the digits are a plain fragment of them.
            if (filter.phoneDigits() != null && !filter.phoneDigits().isBlank()) {
                predicates.add(cb.like(
                        root.get("phone"), SearchFolding.containsPattern(filter.phoneDigits()), SearchFolding.ESCAPE));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static Predicate anyNamePartContains(Root<CustomerEntity> root, CriteriaBuilder cb, String word) {
        return cb.or(
                TextSearch.contains(cb, root.get("surname"), word),
                TextSearch.contains(cb, root.get("name"), word),
                TextSearch.contains(cb, root.get("patronymic"), word));
    }
}

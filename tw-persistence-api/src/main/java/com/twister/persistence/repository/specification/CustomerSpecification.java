package com.twister.persistence.repository.specification;

import com.twister.domain.customer.CustomerFilter;
import com.twister.persistence.entity.CustomerEntity;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

// TODO(tw-45): SQLite's lower() and LIKE fold only ASCII letters, so on SQLite a Cyrillic surname or name is found
//  only in the exact case.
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
                predicates.add(cb.like(root.get("phone"), contains(filter.phoneDigits()), '\\'));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static Predicate anyNamePartContains(Root<CustomerEntity> root, CriteriaBuilder cb, String word) {
        String pattern = contains(word.toLowerCase(Locale.ROOT));
        return cb.or(
                like(cb, root.get("surname"), pattern),
                like(cb, root.get("name"), pattern),
                like(cb, root.get("patronymic"), pattern));
    }

    private static Predicate like(CriteriaBuilder cb, Expression<String> column, String pattern) {
        return cb.like(cb.lower(column), pattern, '\\');
    }

    // A % or _ typed by the user is meant literally.
    private static String contains(String text) {
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}

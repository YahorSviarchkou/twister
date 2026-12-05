package com.twister.persistence.repository.specification;

import com.twister.payload.CustomerFilter;
import com.twister.persistence.entity.CustomerEntity;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.domain.Specification;

// TODO(discuss): SQLite's lower() and LIKE fold only ASCII letters, so on SQLite a Cyrillic surname or name is found
//  only in the exact case. Store normalised search columns, or register a Unicode lower() with the driver?
public final class CustomerSpecification {

    public static Specification<CustomerEntity> search(CustomerFilter filter) {
        return ((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            Optional.ofNullable(filter.surname())
                    .ifPresent(surname ->
                            predicates.add(cb.like(cb.lower(root.get("surname")), "%" + surname.toLowerCase() + "%")));

            Optional.ofNullable(filter.name())
                    .ifPresent(name ->
                            predicates.add(cb.like(cb.lower(root.get("name")), "%" + name.toLowerCase() + "%")));

            // TODO(discuss): the patronymic column is not lowercased, so this search is case-sensitive
            Optional.ofNullable(filter.patronymic())
                    .ifPresent(patronymic ->
                            predicates.add(cb.like(root.get("patronymic"), "%" + patronymic.toLowerCase() + "%")));

            Optional.ofNullable(filter.phone())
                    .ifPresent(phone -> predicates.add(cb.like(root.get("phone"), "%" + phone + "%")));

            return cb.and(predicates.toArray(new Predicate[0]));
        });
    }
}

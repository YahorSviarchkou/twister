package com.twister.persistence.repository.specification;

import com.twister.persistence.entity.reference.ReferenceEntity;
import org.springframework.data.jpa.domain.Specification;

public final class ReferenceSpecification {

    private ReferenceSpecification() {}

    /** References whose name contains the part, ignoring case. */
    public static <T extends ReferenceEntity> Specification<T> nameContains(String part) {
        return (root, query, cb) -> TextSearch.contains(cb, root.get("name"), part);
    }
}

package com.twister.persistence.vehicle;

import com.twister.domain.vehicle.VehicleFilter;
import com.twister.persistence.repository.specification.TextSearch;
import com.twister.persistence.shared.SearchFolding;
import com.twister.workflow.shared.SerialNumbers;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.domain.Specification;

public final class VehicleSpecification {

    public static Specification<VehicleEntity> search(VehicleFilter filter) {
        return ((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            Optional.ofNullable(filter.name())
                    .ifPresent(name -> predicates.add(TextSearch.contains(cb, root.get("name"), name)));

            Optional.ofNullable(filter.model())
                    .ifPresent(model -> predicates.add(TextSearch.contains(cb, root.get("model"), model)));

            Optional.ofNullable(filter.brandId()).ifPresent(brandId -> {
                Join<VehicleEntity, VehicleBrandEntity> brandJoin = root.join("brand");
                predicates.add(cb.equal(brandJoin.get("id"), brandId));
            });

            Optional.ofNullable(filter.serialNumber())
                    .ifPresent(number -> predicates.add(cb.like(
                            serialNumberKey(cb, root.get("serialNumber")),
                            SearchFolding.containsPattern(SerialNumbers.key(number)),
                            SearchFolding.ESCAPE)));

            Optional.ofNullable(filter.vehicleTypeId()).ifPresent(vehicleTypeId -> {
                Join<VehicleEntity, VehicleTypeEntity> typeJoin = root.join("type");
                predicates.add(cb.equal(typeJoin.get("id"), vehicleTypeId));
            });

            Optional.ofNullable(filter.issueYear())
                    .ifPresent(issueYear -> predicates.add(cb.equal(root.get("issueYear"), issueYear)));

            Optional.ofNullable(filter.owner())
                    .ifPresent(owner -> predicates.add(cb.equal(root.get("ownerId"), owner.value())));

            return cb.and(predicates.toArray(new Predicate[0]));
        });
    }

    /** The column as {@link SerialNumbers#key} compares it. */
    private static Expression<String> serialNumberKey(CriteriaBuilder cb, Expression<String> column) {
        Expression<String> folded = cb.function(SearchFolding.FUNCTION, String.class, column);
        return without(cb, without(cb, folded, SerialNumbers.SPACE), SerialNumbers.HYPHEN);
    }

    private static Expression<String> without(CriteriaBuilder cb, Expression<String> text, String part) {
        return cb.function("replace", String.class, text, cb.literal(part), cb.literal(""));
    }
}

package com.twister.persistence.repository.specification;

import com.twister.domain.vehicle.VehicleFilter;
import com.twister.persistence.entity.reference.CountryEntity;
import com.twister.persistence.entity.reference.TransportBrandEntity;
import com.twister.persistence.entity.reference.TransportEntity;
import com.twister.persistence.entity.reference.TransportTypeEntity;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.domain.Specification;

// TODO(discuss): SQLite's lower() and LIKE fold only ASCII letters; see CustomerSpecification.
public final class TransportSpecification {

    public static Specification<TransportEntity> search(VehicleFilter filter) {
        return ((root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            Optional.ofNullable(filter.name())
                    .ifPresent(name ->
                            predicates.add(cb.like(cb.lower(root.get("name")), "%" + name.toLowerCase() + "%")));

            Optional.ofNullable(filter.model())
                    .ifPresent(model ->
                            predicates.add(cb.like(cb.lower(root.get("model")), "%" + model.toLowerCase() + "%")));

            Optional.ofNullable(filter.brandId()).ifPresent(brandId -> {
                Join<TransportEntity, TransportBrandEntity> brandJoin = root.join("brand");
                predicates.add(cb.equal(brandJoin.get("id"), brandId));
            });

            Optional.ofNullable(filter.countryId()).ifPresent(countryId -> {
                Join<TransportEntity, CountryEntity> countryJoin = root.join("country");
                predicates.add(cb.equal(countryJoin.get("id"), countryId));
            });

            Optional.ofNullable(filter.vehicleTypeId()).ifPresent(vehicleTypeId -> {
                Join<TransportEntity, TransportTypeEntity> typeJoin = root.join("type");
                predicates.add(cb.equal(typeJoin.get("id"), vehicleTypeId));
            });

            Optional.ofNullable(filter.issueYear())
                    .ifPresent(issueYear -> predicates.add(cb.equal(root.get("issueYear"), issueYear)));

            Optional.ofNullable(filter.owner())
                    .ifPresent(owner -> predicates.add(cb.equal(root.get("ownerId"), owner.value())));

            return cb.and(predicates.toArray(new Predicate[0]));
        });
    }
}

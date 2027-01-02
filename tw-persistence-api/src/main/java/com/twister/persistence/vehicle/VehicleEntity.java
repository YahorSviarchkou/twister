package com.twister.persistence.entity.reference;

import com.twister.persistence.entity.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A vehicle of one customer, mapped to {@link com.twister.domain.vehicle.Vehicle}. */
@Table(name = "vehicles")
@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class TransportEntity extends AuditableEntity {

    // The domain assigns the id. UUIDs are text in SQLite (tw-docs/adr/0009), the same on every database.
    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 36)
    private UUID id;

    /** The customer by id only, like the order refers to it. */
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "owner_id", length = 36, nullable = false)
    private UUID ownerId;

    @Column(nullable = false)
    private String name;

    private String description;

    private String model;

    private Integer issueYear;

    @ManyToOne
    @JoinColumn(name = "type_id")
    private TransportTypeEntity type;

    @ManyToOne
    @JoinColumn(name = "brand_id")
    private TransportBrandEntity brand;

    @ManyToOne
    @JoinColumn(name = "country_id")
    private CountryEntity country;

    private String sku;

    private String url;

    /** Counts the writes; {@code null} marks a row that is not stored yet. */
    @Version
    private Long version;
}

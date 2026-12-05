package com.twister.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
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

/** A customer; the vehicles refer to it by {@link TransportEntity#getOwnerId() owner id}. */
@Table(name = "customers")
@Entity
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
public class CustomerEntity extends AuditableEntity {

    // The domain assigns the id. UUIDs are text in SQLite (tw-docs/adr/0009), the same on every database.
    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 36)
    UUID id;

    @Column(nullable = false)
    String surname;

    @Column(nullable = false)
    String name;

    @Column(nullable = false)
    String patronymic;

    String phone;

    String email;

    /** Counts the writes; {@code null} marks a row that is not stored yet. */
    @Version
    Long version;
}

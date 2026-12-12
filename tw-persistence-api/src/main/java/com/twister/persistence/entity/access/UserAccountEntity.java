package com.twister.persistence.entity.access;

import com.twister.domain.access.Role;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

/**
 * A row of {@code user_accounts}, see {@code V2__user_accounts.sql}. The id is assigned by the domain, so
 * {@link Persistable} tells Spring Data whether to insert or update.
 */
@Entity
@Table(name = "user_accounts")
public class UserAccountEntity implements Persistable<UUID> {

    @Id
    @JdbcTypeCode(SqlTypes.VARCHAR) // UUIDs are text, see tw-docs/adr/0009
    private UUID id;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(name = "pin_hash", nullable = false)
    private String pinHash;

    @Column(name = "pin_set", nullable = false)
    private boolean pinSet;

    @Column(name = "recovery_code_hash")
    private String recoveryCodeHash;

    @Column(name = "recovery_code_saved", nullable = false)
    private boolean recoveryCodeSaved;

    @Column(nullable = false)
    private boolean active;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_account_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<Role> roles = new HashSet<>();

    @Version
    private long version;

    @Transient
    private boolean isNew;

    protected UserAccountEntity() {}

    /** A new row; its first version comes from the domain, as Hibernate keeps an initial version that is not negative. */
    public UserAccountEntity(UUID id, long version) {
        this.id = id;
        this.version = version;
        this.isNew = true;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        isNew = false;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getPinHash() {
        return pinHash;
    }

    public void setPinHash(String pinHash) {
        this.pinHash = pinHash;
    }

    public boolean isPinSet() {
        return pinSet;
    }

    public void setPinSet(boolean pinSet) {
        this.pinSet = pinSet;
    }

    public String getRecoveryCodeHash() {
        return recoveryCodeHash;
    }

    public void setRecoveryCodeHash(String recoveryCodeHash) {
        this.recoveryCodeHash = recoveryCodeHash;
    }

    public boolean isRecoveryCodeSaved() {
        return recoveryCodeSaved;
    }

    public void setRecoveryCodeSaved(boolean recoveryCodeSaved) {
        this.recoveryCodeSaved = recoveryCodeSaved;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Set<Role> getRoles() {
        return roles.isEmpty() ? Set.of() : EnumSet.copyOf(roles);
    }

    /** Changes the stored collection in place, so that equal roles leave the row and its version untouched. */
    public void setRoles(Set<Role> newRoles) {
        roles.retainAll(newRoles);
        roles.addAll(newRoles);
    }

    public long getVersion() {
        return version;
    }
}

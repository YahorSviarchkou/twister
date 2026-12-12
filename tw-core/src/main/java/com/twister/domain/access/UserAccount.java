package com.twister.domain.access;

import com.twister.domain.shared.DomainException;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A staff account. Accounts are deactivated, never deleted, so that histories keep their
 * authors. Rules that need all accounts, such as keeping one active owner, belong to the use cases.
 */
public final class UserAccount {

    private final UserId id;
    private String displayName;
    private EnumSet<Role> roles;
    private PinHash pinHash;
    private boolean hasPin;
    private Optional<RecoveryCodeHash> recoveryCode = Optional.empty();
    private boolean recoveryCodeSaved;
    private boolean active;
    private final long version;

    private UserAccount(
            UserId id,
            String displayName,
            Set<Role> roles,
            PinHash pinHash,
            boolean hasPin,
            boolean active,
            long version) {
        this.id = Objects.requireNonNull(id, "id");
        this.displayName = validName(displayName);
        this.roles = validRoles(roles);
        this.pinHash = Objects.requireNonNull(pinHash, "pinHash");
        this.hasPin = hasPin;
        requireOwnerPin(this.roles);
        this.active = active;
        this.version = version;
    }

    /** A new, active account. */
    public static UserAccount create(UserId id, String displayName, Set<Role> roles, PinHash pinHash) {
        return new UserAccount(id, displayName, roles, pinHash, true, true, 0);
    }

    public static UserAccount createWithoutPin(UserId id, String displayName, Set<Role> roles, PinHash placeholder) {
        return new UserAccount(id, displayName, roles, placeholder, false, true, 0);
    }

    public static UserAccount restore(Snapshot snapshot) {
        var account = new UserAccount(
                snapshot.id(),
                snapshot.displayName(),
                snapshot.roles(),
                snapshot.pinHash(),
                snapshot.hasPin(),
                snapshot.active(),
                snapshot.version());
        if (snapshot.recoveryCode().isPresent() && !account.roles.contains(Role.OWNER)) {
            throw new NotActiveOwnerException();
        }
        account.recoveryCode = snapshot.recoveryCode();
        if (snapshot.recoveryCodeSaved()) {
            account.confirmRecoveryCodeSaved();
        }
        return account;
    }

    public Snapshot snapshot() {
        return new Snapshot(id, displayName, roles, pinHash, hasPin, active, version, recoveryCode, recoveryCodeSaved);
    }

    /** Changes the name and the roles together, or neither if one of them is invalid. */
    public void update(String displayName, Set<Role> roles) {
        String name = validName(displayName);
        EnumSet<Role> newRoles = validRoles(roles);
        requireOwnerPin(newRoles);
        this.displayName = name;
        this.roles = newRoles;
        if (!newRoles.contains(Role.OWNER)) {
            dropRecoveryCode();
        }
    }

    public void changePin(PinHash pinHash) {
        this.pinHash = Objects.requireNonNull(pinHash, "pinHash");
        hasPin = true;
    }

    public void setPin(PinHash pinHash) {
        if (hasPin) {
            throw new DomainException("access.pin.alreadySet");
        }
        changePin(pinHash);
    }

    public void deactivate() {
        active = false;
        dropRecoveryCode();
    }

    public void reactivate() {
        requireOwnerPin(roles);
        active = true;
    }

    public boolean isActiveOwner() {
        return active && roles.contains(Role.OWNER);
    }

    public void issueRecoveryCode(RecoveryCodeHash hash) {
        if (!isActiveOwner()) {
            throw new NotActiveOwnerException();
        }
        recoveryCode = Optional.of(hash);
        recoveryCodeSaved = false;
    }

    public void confirmRecoveryCodeSaved() {
        if (recoveryCode.isEmpty()) {
            throw new DomainException("access.recovery.none");
        }
        recoveryCodeSaved = true;
    }

    public void dropRecoveryCode() {
        recoveryCode = Optional.empty();
        recoveryCodeSaved = false;
    }

    public Optional<RecoveryCodeHash> recoveryCode() {
        return recoveryCode;
    }

    public boolean hasSavedRecoveryCode() {
        return recoveryCodeSaved;
    }

    /** Who acts in the use cases once this person has signed in. */
    public Actor toActor() {
        return new Actor(id, displayName, roles);
    }

    public UserId id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public Set<Role> roles() {
        return Set.copyOf(roles);
    }

    public PinHash pinHash() {
        return pinHash;
    }

    public boolean hasPin() {
        return hasPin;
    }

    public boolean active() {
        return active;
    }

    /** The optimistic locking version of the stored account; the domain never changes it. */
    public long version() {
        return version;
    }

    private static String validName(String displayName) {
        String name = displayName == null ? "" : displayName.strip();
        if (name.isEmpty()) {
            throw new DomainException("access.user.name.missing");
        }
        return name;
    }

    private static EnumSet<Role> validRoles(Set<Role> roles) {
        if (roles == null || roles.isEmpty()) {
            throw new DomainException("access.user.roles.empty");
        }
        return EnumSet.copyOf(roles);
    }

    private void requireOwnerPin(Set<Role> roles) {
        if (!hasPin && roles.contains(Role.OWNER)) {
            throw new OwnerPinRequiredException();
        }
    }

    /**
     * The stored form of an account.
     *
     * @param version the optimistic locking version the adapter compares on save
     */
    public record Snapshot(
            UserId id,
            String displayName,
            Set<Role> roles,
            PinHash pinHash,
            boolean hasPin,
            boolean active,
            long version,
            Optional<RecoveryCodeHash> recoveryCode,
            boolean recoveryCodeSaved) {

        public Snapshot {
            roles = Set.copyOf(roles);
            Objects.requireNonNull(recoveryCode, "recoveryCode");
        }
    }
}

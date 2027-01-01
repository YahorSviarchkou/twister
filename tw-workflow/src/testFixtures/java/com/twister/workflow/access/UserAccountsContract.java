package com.twister.workflow.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.access.PinHash;
import com.twister.domain.access.RecoveryCodeHash;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The {@link UserAccounts} contract. Every implementation extends this class, so the in-memory fake the scenarios run
 * on and the storage adapter behave the same.
 */
public abstract class UserAccountsContract {

    private static final PinHash HASH = new PinHash("{fake}1234");

    /** A new, empty repository for each test. */
    protected abstract UserAccounts accounts();

    @Test
    void savedAccountIsFoundAsSaved() {
        UserAccounts accounts = accounts();
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK, Role.MECHANIC), HASH);

        accounts.save(account);

        UserAccount found = accounts.get(account.id());
        assertThat(found.displayName()).isEqualTo("Anna");
        assertThat(found.roles()).containsExactlyInAnyOrder(Role.FRONT_DESK, Role.MECHANIC);
        assertThat(found.pinHash()).isEqualTo(HASH);
        assertThat(found.hasPin()).isTrue();
        assertThat(found.active()).isTrue();
        assertThat(found.version()).isEqualTo(1);
    }

    @Test
    void persistsAnAccountWithoutAPinAndItsFirstPin() {
        UserAccounts accounts = accounts();
        var placeholder = new PinHash("{fake}random-value");
        var account = UserAccount.createWithoutPin(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), placeholder);
        accounts.save(account);

        UserAccount loaded = accounts.get(account.id());
        assertThat(loaded.hasPin()).isFalse();
        assertThat(loaded.pinHash()).isEqualTo(placeholder);
        loaded.setPin(HASH);
        accounts.save(loaded);

        UserAccount saved = accounts.get(account.id());
        assertThat(saved.hasPin()).isTrue();
        assertThat(saved.pinHash()).isEqualTo(HASH);
        assertThat(saved.version()).isEqualTo(2);
    }

    @Test
    void unknownAccountIsNotFound() {
        UserAccounts accounts = accounts();
        UserId unknown = UserId.newId();

        assertThat(accounts.find(unknown)).isEmpty();
        assertThatThrownBy(() -> accounts.get(unknown))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("user.notFound"));
    }

    @Test
    void persistsIssuingConfirmingAndDroppingAnOwnerRecoveryCode() {
        UserAccounts accounts = accounts();
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.OWNER), HASH);
        var hash = new RecoveryCodeHash("{fake}2345ABCD");
        account.issueRecoveryCode(hash);
        accounts.save(account);

        UserAccount issued = accounts.get(account.id());
        assertThat(issued.recoveryCode()).contains(hash);
        assertThat(issued.hasSavedRecoveryCode()).isFalse();
        issued.confirmRecoveryCodeSaved();
        accounts.save(issued);

        UserAccount confirmed = accounts.get(account.id());
        assertThat(confirmed.recoveryCode()).contains(hash);
        assertThat(confirmed.hasSavedRecoveryCode()).isTrue();
        confirmed.dropRecoveryCode();
        accounts.save(confirmed);

        UserAccount dropped = accounts.get(account.id());
        assertThat(dropped.recoveryCode()).isEmpty();
        assertThat(dropped.hasSavedRecoveryCode()).isFalse();
    }

    @Test
    void listsActiveAndInactiveAccounts() {
        UserAccounts accounts = accounts();
        var active = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.OWNER), HASH);
        var inactive = UserAccount.create(UserId.newId(), "Oleg", Set.of(Role.MECHANIC), HASH);
        inactive.deactivate();

        accounts.save(active);
        accounts.save(inactive);

        assertThat(accounts.all())
                .extracting(UserAccount::id, UserAccount::active)
                .containsExactlyInAnyOrder(tuple(active.id(), true), tuple(inactive.id(), false));
    }

    @Test
    void everySaveStoresTheChangesAndIncreasesTheVersion() {
        UserAccounts accounts = accounts();
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK, Role.MECHANIC), HASH);
        accounts.save(account);

        UserAccount loaded = accounts.get(account.id());
        loaded.update("Anna K.", Set.of(Role.OWNER));
        loaded.changePin(new PinHash("{fake}5678"));
        loaded.deactivate();
        accounts.save(loaded);

        UserAccount reloaded = accounts.get(account.id());
        assertThat(reloaded.version()).isEqualTo(2);
        assertThat(reloaded.displayName()).isEqualTo("Anna K.");
        assertThat(reloaded.roles()).containsExactly(Role.OWNER);
        assertThat(reloaded.pinHash()).isEqualTo(new PinHash("{fake}5678"));
        assertThat(reloaded.active()).isFalse();
    }

    @Test
    void aSaveThatChangesNothingKeepsTheVersion() {
        UserAccounts accounts = accounts();
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), HASH);
        accounts.save(account);

        accounts.save(accounts.get(account.id()));

        assertThat(accounts.get(account.id()).version()).isEqualTo(1);
    }

    @Test
    void accountChangedBySomeoneElseSinceLoadingIsNotOverwritten() {
        UserAccounts accounts = accounts();
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), HASH);
        accounts.save(account);
        UserAccount loadedEarlier = accounts.get(account.id());
        UserAccount loadedLater = accounts.get(account.id());
        loadedLater.update("Anna K.", Set.of(Role.FRONT_DESK));
        accounts.save(loadedLater);

        loadedEarlier.deactivate();

        assertThatThrownBy(() -> accounts.save(loadedEarlier))
                .isInstanceOf(StaleDataException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("user.stale"));
        UserAccount stored = accounts.get(account.id());
        assertThat(stored.active()).isTrue();
        assertThat(stored.displayName()).isEqualTo("Anna K.");
    }

    @Test
    void newAccountCannotReplaceAStoredOne() {
        UserAccounts accounts = accounts();
        var account = UserAccount.create(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK), HASH);
        accounts.save(account);

        assertThatThrownBy(() -> accounts.save(account)).isInstanceOf(StaleDataException.class);
        assertThat(accounts.get(account.id()).version()).isEqualTo(1);
    }
}

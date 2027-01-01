package com.twister.workflow.access;

import static com.twister.workflow.access.AccessEventKind.OWNER_PIN_RESET;
import static com.twister.workflow.access.AccessEventKind.RECOVERED_WITH_CODE;
import static com.twister.workflow.access.AccessEventKind.RECOVERY_CODE_ISSUED;
import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.access.PinHash;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

public abstract class AccessEventsContract {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");

    protected abstract AccessEvents events();

    protected abstract UserAccounts accounts();

    @Test
    void eventsAreNumberedInTheOrderTheyAreStoredWhateverTheirTime() {
        UserId subject = owner("Anna");
        UserId actor = owner("Ivan");
        assertThat(events().lastSeq()).isZero();
        var first = events().record(new AccessEvent(RECOVERY_CODE_ISSUED, subject, subject, NOW));
        // The clock went back: the order of storing still counts.
        var second = events().record(new AccessEvent(RECOVERED_WITH_CODE, subject, subject, NOW.minusSeconds(60)));
        var third = events().record(new AccessEvent(OWNER_PIN_RESET, subject, actor, NOW.plusNanos(10)));

        assertThat(first.seq()).isPositive();
        assertThat(second.seq()).isGreaterThan(first.seq());
        assertThat(third.seq()).isGreaterThan(second.seq());
        assertThat(events().lastSeq()).isEqualTo(third.seq());
        assertThat(events().after(first.seq())).containsExactly(second, third);
        assertThat(events().after(third.seq())).isEmpty();
    }

    @Test
    void latestMatchesBothSubjectAndKind() {
        UserId anna = owner("Anna");
        UserId ivan = owner("Ivan");
        events().record(new AccessEvent(RECOVERED_WITH_CODE, anna, anna, NOW.plusSeconds(1)));
        var latest = events().record(new AccessEvent(RECOVERED_WITH_CODE, anna, anna, NOW));
        events().record(new AccessEvent(OWNER_PIN_RESET, anna, ivan, NOW.plusSeconds(2)));
        events().record(new AccessEvent(RECOVERED_WITH_CODE, ivan, ivan, NOW.plusSeconds(3)));

        assertThat(events().latest(anna, RECOVERED_WITH_CODE)).contains(latest);
        assertThat(events().latest(anna, RECOVERY_CODE_ISSUED)).isEmpty();
    }

    @Test
    void aModeChangeKeepsBothModesAndTheActingOwner() {
        UserId owner = owner("Anna");
        var event = AccessEvent.signInModeChanged(owner, NOW, SignInMode.PIN, SignInMode.NAME_PICK);

        var stored = events().record(event);

        assertThat(events().after(0)).containsExactly(event.withSeq(stored.seq()));
        assertThat(events().latest(owner, AccessEventKind.SIGN_IN_MODE_CHANGED)).contains(stored);
    }

    @Test
    void aRolesChangeKeepsTheRolesBeforeAndAfter() {
        UserId owner = owner("Anna");
        UserId ivan = owner("Ivan");
        var created = events().record(AccessEvent.rolesChanged(
                AccessEventKind.USER_CREATED, ivan, owner, NOW, Set.of(), Set.of(Role.OWNER)));
        var changed = events().record(AccessEvent.rolesChanged(
                AccessEventKind.USER_ROLES_CHANGED,
                ivan,
                owner,
                NOW,
                Set.of(Role.OWNER),
                Set.of(Role.FRONT_DESK, Role.MECHANIC)));

        assertThat(events().after(0)).containsExactly(created, changed);
        assertThat(events().latest(ivan, AccessEventKind.USER_ROLES_CHANGED)
                        .orElseThrow()
                        .rolesChange())
                .contains(new AccessEvent.RolesChange(Set.of(Role.OWNER), Set.of(Role.FRONT_DESK, Role.MECHANIC)));
    }

    @Test
    void everyKindOfAStaffChangeIsStored() {
        UserId owner = owner("Anna");
        UserId ivan = owner("Ivan");
        for (AccessEventKind kind : List.of(
                AccessEventKind.USER_DEACTIVATED, AccessEventKind.USER_REACTIVATED, AccessEventKind.USER_PIN_RESET)) {
            var stored = events().record(new AccessEvent(kind, ivan, owner, NOW));
            assertThat(events().latest(ivan, kind)).contains(stored);
        }
    }

    @Test
    void readPositionsAreIndependentAndAnOlderAcknowledgmentDoesNotReopenNotices() {
        UserId anna = owner("Anna");
        UserId ivan = owner("Ivan");
        assertThat(events().seenUpTo(anna)).isEmpty();
        events().markSeen(anna, 3);
        events().markSeen(anna, 5);
        events().markSeen(anna, 4);
        events().markSeen(ivan, 7);

        assertThat(events().seenUpTo(anna)).contains(5L);
        assertThat(events().seenUpTo(ivan)).contains(7L);
    }

    private UserId owner(String name) {
        UserId id = UserId.newId();
        accounts().save(UserAccount.create(id, name, Set.of(Role.OWNER), new PinHash("{fake}1357")));
        return id;
    }
}

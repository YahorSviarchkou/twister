package com.twister.workflow.access;

import static com.twister.workflow.access.AccessEventKind.OWNER_PIN_RESET;
import static com.twister.workflow.access.AccessEventKind.RECOVERED_WITH_CODE;
import static com.twister.workflow.access.AccessEventKind.RECOVERY_CODE_ISSUED;
import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.access.PinHash;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

public abstract class AccessEventsContract {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");

    protected abstract AccessEvents events();

    protected abstract UserAccounts accounts();

    @Test
    void eventsSinceTheCutoffAreExclusiveAndOldestFirst() {
        UserId subject = owner("Anna");
        UserId actor = owner("Ivan");
        var cutoff = new AccessEvent(RECOVERY_CODE_ISSUED, subject, subject, NOW);
        var earlier = new AccessEvent(RECOVERED_WITH_CODE, subject, subject, NOW.plusNanos(1));
        var later = new AccessEvent(OWNER_PIN_RESET, subject, actor, NOW.plusNanos(10));
        events().record(later);
        events().record(earlier);
        events().record(cutoff);

        assertThat(events().since(NOW)).containsExactly(earlier, later);
        assertThat(events().since(later.at())).isEmpty();
    }

    @Test
    void latestMatchesBothSubjectAndKind() {
        UserId anna = owner("Anna");
        UserId ivan = owner("Ivan");
        var latest = new AccessEvent(RECOVERED_WITH_CODE, anna, anna, NOW.plusSeconds(1));
        events().record(latest);
        events().record(new AccessEvent(RECOVERED_WITH_CODE, anna, anna, NOW));
        events().record(new AccessEvent(OWNER_PIN_RESET, anna, ivan, NOW.plusSeconds(2)));
        events().record(new AccessEvent(RECOVERED_WITH_CODE, ivan, ivan, NOW.plusSeconds(3)));

        assertThat(events().latest(anna, RECOVERED_WITH_CODE)).contains(latest);
        assertThat(events().latest(anna, RECOVERY_CODE_ISSUED)).isEmpty();
    }

    @Test
    void readPositionsAreIndependentAndAnOlderAcknowledgmentDoesNotReopenNotices() {
        UserId anna = owner("Anna");
        UserId ivan = owner("Ivan");
        assertThat(events().seenUntil(anna)).isEmpty();
        events().markSeen(anna, NOW);
        events().markSeen(anna, NOW.plusNanos(1));
        events().markSeen(anna, NOW);
        events().markSeen(ivan, NOW.plusNanos(2));

        assertThat(events().seenUntil(anna)).contains(NOW.plusNanos(1));
        assertThat(events().seenUntil(ivan)).contains(NOW.plusNanos(2));
    }

    private UserId owner(String name) {
        UserId id = UserId.newId();
        accounts().save(UserAccount.create(id, name, Set.of(Role.OWNER), new PinHash("{fake}1357")));
        return id;
    }
}

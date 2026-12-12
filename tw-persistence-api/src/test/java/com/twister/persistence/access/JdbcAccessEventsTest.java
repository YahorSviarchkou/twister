package com.twister.persistence.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.PinHash;
import com.twister.domain.access.RecoveryCodeHash;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.access.AccessEvent;
import com.twister.workflow.access.AccessEventKind;
import com.twister.workflow.access.AccessEvents;
import com.twister.workflow.access.AccessEventsContract;
import com.twister.workflow.access.AccessSettingsStore;
import com.twister.workflow.access.UserAccounts;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcAccessEventsTest extends AccessEventsContract {

    @Autowired
    private AccessEvents events;

    @Autowired
    private UserAccounts accounts;

    @Autowired
    private AccessSettingsStore settings;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PlatformTransactionManager transactions;

    @BeforeEach
    void emptyTables() {
        SqliteTables.clear(dataSource);
    }

    @Override
    protected AccessEvents events() {
        return events;
    }

    @Override
    protected UserAccounts accounts() {
        return accounts;
    }

    @Test
    void settingsAccountChangesEventsAndReadPositionsRollBackTogether() {
        var id = UserId.newId();
        var owner = UserAccount.create(id, "Anna", Set.of(Role.OWNER), new PinHash("{fake}1357"));
        owner.issueRecoveryCode(new RecoveryCodeHash("{fake}2345ABCD"));
        var now = Instant.parse("2026-12-05T10:00:00Z");
        var event = new AccessEvent(UUID.randomUUID(), 0, AccessEventKind.RECOVERY_CODE_ISSUED, id, id, now);

        new TransactionTemplate(transactions).executeWithoutResult(transaction -> {
            settings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
            accounts.save(owner);
            var stored = events.record(event);
            events.markSeen(id, stored.seq());
            assertThat(events.latest(id, event.kind())).contains(stored);
            assertThat(events.seenUpTo(id)).contains(stored.seq());
            assertThat(settings.load()).isEqualTo(new AccessSettings(SignInMode.NAME_PICK, 1));
            transaction.setRollbackOnly();
        });

        assertThat(accounts.find(id)).isEmpty();
        assertThat(events.latest(id, event.kind())).isEmpty();
        assertThat(events.seenUpTo(id)).isEmpty();
        assertThat(events.lastSeq()).isZero();
        assertThat(settings.load()).isEqualTo(AccessSettings.defaults());
    }
}

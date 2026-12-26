package com.twister.workflow.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.access.AccessTestWorkflow;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BackupScenarioTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private static final Path DRIVE = Path.of("drive");

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final BackupTestWorkflow workflow = new BackupTestWorkflow(session, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void theOwnerChoosesASecondFolderAndStopsUsingIt() {
        signIn(Role.OWNER);

        var chosen = workflow.changeFolder.handle(new ChangeBackupFolder(DRIVE));

        assertThat(chosen.second()).isEqualTo(new BackupPlace(DRIVE, NOW, null));
        assertThat(workflow.show.handle(new ShowBackups())).isEqualTo(chosen);
        assertThat(workflow.changeFolder.handle(new ChangeBackupFolder(null)).second())
                .isNull();
    }

    @Test
    void aCopyThatFailsIsReportedInTheStatus() {
        signIn(Role.OWNER);
        workflow.changeFolder.handle(new ChangeBackupFolder(DRIVE));
        workflow.backups.broken.add(DRIVE);

        var status = workflow.copyNow.handle(new CopyDatabaseNow());

        assertThat(status.main().failingSince()).isNull();
        assertThat(status.second().failingSince()).isEqualTo(NOW);
    }

    @Test
    void onlyTheOwnerSeesAndChangesThem() {
        for (Role role : Role.values()) {
            if (role == Role.OWNER) {
                continue;
            }
            signIn(role);
            assertThatThrownBy(() -> workflow.show.handle(new ShowBackups())).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> workflow.copyNow.handle(new CopyDatabaseNow()))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> workflow.changeFolder.handle(new ChangeBackupFolder(DRIVE)))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> workflow.copies.handle(new ListDatabaseCopies()))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> workflow.prepareRestore.handle(new PrepareRestore(DRIVE)))
                    .isInstanceOf(AccessDeniedException.class);
        }
        assertThat(workflow.restores.prepared).isNull();
        assertThat(workflow.backups.status().second()).isNull();
    }

    @Test
    void theOwnerPreparesACopyForTheNextStart() {
        signIn(Role.OWNER);
        var copy = new DatabaseCopy(DRIVE.resolve("copy.db"), NOW);
        workflow.restores.copies.add(copy);

        assertThat(workflow.copies.handle(new ListDatabaseCopies())).containsExactly(copy);
        workflow.prepareRestore.handle(new PrepareRestore(copy.file()));

        assertThat(workflow.restores.prepared).isEqualTo(copy.file());
    }

    @Test
    void aPlaceIsOverdueAfterTwoDaysOfFailures() {
        Instant threeDaysAgo = NOW.minus(Duration.ofDays(3));
        Instant yesterday = NOW.minus(Duration.ofDays(1));

        // Copying works, or the workshop was closed for three days and the start has not copied yet.
        assertThat(new BackupPlace(DRIVE, yesterday, null).overdue(NOW)).isFalse();
        assertThat(new BackupPlace(DRIVE, threeDaysAgo, null).overdue(NOW)).isFalse();
        assertThat(new BackupPlace(DRIVE, null, null).overdue(NOW)).isFalse();
        // It fails: counted from the last good copy, or from the first failure if there never was one.
        assertThat(new BackupPlace(DRIVE, yesterday, NOW).overdue(NOW)).isFalse();
        assertThat(new BackupPlace(DRIVE, threeDaysAgo, NOW).overdue(NOW)).isTrue();
        assertThat(new BackupPlace(DRIVE, null, yesterday).overdue(NOW)).isFalse();
        assertThat(new BackupPlace(DRIVE, null, threeDaysAgo).overdue(NOW)).isTrue();
    }

    @Test
    void theStatusIsOverdueWhenEitherPlaceIs() {
        var fine = new BackupPlace(InMemoryBackups.MAIN, NOW, null);
        var failing = new BackupPlace(DRIVE, NOW.minus(Duration.ofDays(5)), NOW.minus(Duration.ofDays(4)));

        assertThat(new BackupStatus(fine, failing).overdue(NOW)).isTrue();
        assertThat(new BackupStatus(failing, null).overdue(NOW)).isTrue();
        assertThat(new BackupStatus(fine, null).overdue(NOW)).isFalse();
        assertThat(new BackupStatus(null, null).overdue(NOW)).isFalse();
    }

    private void signIn(Role role) {
        session.actor = new Actor(UserId.newId(), "Oleg", Set.of(role));
    }
}

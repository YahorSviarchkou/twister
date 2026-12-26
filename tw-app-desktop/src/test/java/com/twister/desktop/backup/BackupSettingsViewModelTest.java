package com.twister.desktop.backup;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.RolePermissions;
import com.twister.workflow.backup.BackupTestWorkflow;
import com.twister.workflow.backup.InMemoryBackups;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BackupSettingsViewModelTest {

    private static final Path DRIVE = Path.of("drive");

    private final MovableClock clock = new MovableClock();
    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final BackupTestWorkflow workflow = new BackupTestWorkflow(session, clock);
    private final BackupSettingsViewModel model = modelOn(new DirectBackground());

    @BeforeEach
    void ownerIsSignedIn() {
        signIn(Role.OWNER);
    }

    @Test
    void theOwnerChoosesASecondFolderAndStopsUsingIt() {
        model.load();
        assertThat(model.shownProperty().get()).isTrue();
        assertThat(model.doneKeyProperty().get()).isNull();

        model.useSecondFolder(DRIVE);

        assertThat(model.statusProperty().get().second().folder()).isEqualTo(DRIVE);
        assertThat(model.doneKeyProperty().get()).isEqualTo("backups.second.used");

        model.useSecondFolder(null);

        assertThat(model.statusProperty().get().second()).isNull();
        assertThat(model.doneKeyProperty().get()).isEqualTo("backups.second.stopped");
    }

    @Test
    void aRefusedFolderKeepsTheOneBeforeItAndSaysWhy() {
        model.load();
        model.useSecondFolder(DRIVE);
        Path broken = Path.of("broken");
        workflow.backups.broken.add(broken);

        model.useSecondFolder(broken);

        assertThat(model.errorKeyProperty().get()).isEqualTo("backup.folder.unusable");
        assertThat(model.doneKeyProperty().get()).isNull();
        assertThat(model.statusProperty().get().second().folder()).isEqualTo(DRIVE);
    }

    @Test
    void theOwnerIsWarnedAfterTwoDaysWithoutACopyAndNotOnceItWorksAgain() {
        model.load();
        model.copyNow();
        assertThat(model.doneKeyProperty().get()).isEqualTo("backups.copied");
        workflow.backups.broken.add(InMemoryBackups.MAIN);
        clock.now = clock.now.plus(Duration.ofDays(1));

        model.copyNow();

        assertThat(model.doneKeyProperty().get()).isNull();
        assertThat(model.statusProperty().get().main().failingSince()).isEqualTo(clock.now);
        assertThat(model.overdueProperty().get()).isFalse();

        clock.now = clock.now.plus(Duration.ofDays(1));
        model.load();
        assertThat(model.overdueProperty().get()).isTrue();

        workflow.backups.broken.clear();
        model.copyNow();
        assertThat(model.overdueProperty().get()).isFalse();
    }

    @Test
    void theOthersSeeNothingAlsoWhenTheAnswerComesAfterTheOwnerLeft() {
        workflow.backups.broken.add(InMemoryBackups.MAIN);
        workflow.backups.copyNow();
        clock.now = clock.now.plus(Duration.ofDays(3));
        var held = new HeldBackground();
        var slow = modelOn(held);
        slow.load();
        signIn(Role.MECHANIC);
        slow.load();

        held.finishAll();

        assertThat(slow.shownProperty().get()).isFalse();
        assertThat(slow.overdueProperty().get()).isFalse();
        session.actor = null;
        model.load();
        assertThat(model.shownProperty().get()).isFalse();
    }

    @Test
    void afterAnUnexpectedFailureTheButtonsWorkAgain() {
        var broken = modelOn(new FailingBackground());

        broken.copyNow();

        assertThat(broken.busyProperty().get()).isFalse();
    }

    private BackupSettingsViewModel modelOn(Background background) {
        return new BackupSettingsViewModel(
                workflow.show,
                workflow.copyNow,
                workflow.changeFolder,
                new RolePermissions(),
                session,
                clock,
                background);
    }

    private void signIn(Role role) {
        session.actor = new Actor(UserId.newId(), "Oleg", Set.of(role));
    }

    private static final class MovableClock extends Clock {

        private Instant now = Instant.parse("2026-12-25T10:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}

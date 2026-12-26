package com.twister.persistence.shared.backup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.shared.DomainException;
import com.twister.persistence.SqliteTestDatabase;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Copies of a real SQLite file brought to another folder, which stands for another drive. */
class SecondBackupFolderTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    @TempDir
    Path temporaryFolder;

    private Path dataFolder;
    private Path backups;
    private Path drive;
    private DriverManagerDataSource dataSource;
    private Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @BeforeEach
    void createFolders() throws IOException {
        dataFolder = Files.createDirectory(temporaryFolder.resolve("data"));
        backups = dataFolder.resolve("backups");
        drive = Files.createDirectory(temporaryFolder.resolve("René's drive"));
        dataSource = new DriverManagerDataSource(SqliteTestDatabase.url(dataFolder.resolve("twister.db")));
        Flyway.configure().dataSource(dataSource).load().migrate();
    }

    @Test
    void theChosenFolderGetsACopyAtOnceAndIsRemembered() throws IOException {
        Files.createDirectories(backups);
        Files.writeString(backups.resolve("twister-20261201-100000-000-schema-13.db"), "before the update");
        Files.writeString(backups.resolve("twister-20261224-190000-000-exit.db"), "yesterday");

        new Parts().second.useSecondFolder(drive);

        // All kept copies, only finished ones and never the live database.
        assertThat(fileNames(drive))
                .containsExactlyInAnyOrder(
                        "twister-20261201-100000-000-schema-13.db",
                        "twister-20261224-190000-000-exit.db",
                        "twister-20261225-100000-000-manual.db");
        assertThat(drive.resolve("twister-20261225-100000-000-manual.db"))
                .hasSameBinaryContentAs(backups.resolve("twister-20261225-100000-000-manual.db"));
        var status = new Parts().second.status();
        assertThat(status.second().folder()).isEqualTo(drive);
        assertThat(status.second().lastCopy()).isEqualTo(NOW);
        assertThat(status.main().lastCopy()).isEqualTo(NOW);
    }

    @Test
    void aDriveThatIsAwayFailsWithoutHoldingUpTheMainCopy() throws IOException {
        new Parts().second.useSecondFolder(drive);
        Path away = Files.move(drive, temporaryFolder.resolve("unplugged"));
        clock = Clock.fixed(NOW.plus(Duration.ofDays(1)), ZoneOffset.UTC);
        new Parts().second.copyNow();
        clock = Clock.fixed(NOW.plus(Duration.ofDays(2)), ZoneOffset.UTC);
        var parts = new Parts();

        parts.second.copyNow();

        var status = parts.second.status();
        assertThat(status.main().failingSince()).isNull();
        assertThat(status.main().lastCopy()).isEqualTo(clock.instant());
        assertThat(status.second().lastCopy()).isEqualTo(NOW);
        assertThat(status.second().failingSince()).isEqualTo(NOW.plus(Duration.ofDays(1)));
        assertThat(status.overdue(clock.instant())).isTrue();
        assertThat(drive).doesNotExist();

        Files.move(away, drive);
        parts.second.update();

        assertThat(parts.second.status().overdue(clock.instant())).isFalse();
        assertThat(parts.second.status().second().lastCopy()).isEqualTo(clock.instant());
        // Also the day the drive was away.
        assertThat(fileNames(drive))
                .containsExactlyInAnyOrder(
                        "twister-20261225-100000-000-manual.db",
                        "twister-20261226-100000-000-manual.db",
                        "twister-20261227-100000-000-manual.db");
    }

    @Test
    void aCopyThatReachedTheDriveCountsEvenIfAnOlderOneFails() throws IOException {
        var parts = new Parts();
        parts.second.useSecondFolder(drive);
        clock = Clock.fixed(NOW.plus(Duration.ofDays(3)), ZoneOffset.UTC);
        parts = new Parts();
        Files.writeString(backups.resolve("twister-20261220-100000-000-exit.db"), "older");
        Files.createDirectories(
                drive.resolve("twister-20261220-100000-000-exit.db").resolve("x"));

        parts.second.copyNow();

        var second = parts.second.status().second();
        assertThat(second.failingSince()).isEqualTo(clock.instant());
        assertThat(second.lastCopy()).isEqualTo(clock.instant());
        assertThat(second.overdue(clock.instant())).isFalse();
    }

    @Test
    void aCopyDatedAheadByAWrongClockHidesNothing() throws IOException {
        Files.createDirectories(backups);
        Files.writeString(backups.resolve("twister-20271225-100000-000-exit.db"), "from the future");

        new Parts().second.useSecondFolder(drive);

        assertThat(fileNames(drive)).contains("twister-20261225-100000-000-manual.db");
        var status = new Parts().second.status();
        assertThat(status.main().lastCopy()).isEqualTo(NOW);
        assertThat(status.second().lastCopy()).isEqualTo(NOW);
    }

    @Test
    void aChoiceThatCannotBeSavedIsNotConfirmed() throws IOException {
        var second = new Parts().second;
        second.useSecondFolder(drive);
        // Its temporary file cannot be written.
        Files.createDirectory(dataFolder.resolve("backup.properties.tmp"));

        assertThatThrownBy(() -> second.useSecondFolder(null))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        refused -> assertThat(refused.messageKey()).isEqualTo("backup.folder.notSaved"));

        assertThat(second.status().second().folder()).isEqualTo(drive);
    }

    @Test
    void aFailedMainCopyIsRememberedUntilOneWorks() throws IOException {
        Files.writeString(backups, "a file where the folder should be");
        new Parts().backup.create("startup");

        assertThat(new Parts().second.status().main().failingSince()).isEqualTo(NOW);

        Files.delete(backups);
        new Parts().backup.create("exit");

        assertThat(new Parts().second.status().main().failingSince()).isNull();
    }

    @Test
    void anUnsuitableFolderIsRefusedAndTheOneBeforeItStays() throws IOException {
        var second = new Parts().second;
        second.useSecondFolder(drive);
        Path inside = Files.createDirectory(dataFolder.resolve("more"));
        Path blocked = Files.createDirectory(temporaryFolder.resolve("blocked"));
        // The name of the copy is taken by a folder, so it cannot be written.
        Files.createDirectories(
                blocked.resolve("twister-20261225-100000-000-manual.db").resolve("x"));

        assertRefused(second, temporaryFolder.resolve("nowhere"), "backup.folder.missing");
        assertRefused(second, inside, "backup.folder.inside");
        assertRefused(second, dataFolder, "backup.folder.inside");
        assertRefused(second, blocked, "backup.folder.unusable");

        assertThat(second.status().second().folder()).isEqualTo(drive);
        second.useSecondFolder(null);
        assertThat(new Parts().second.status().second()).isNull();
        assertThat(fileNames(drive)).isNotEmpty();
    }

    @Test
    void theScheduleCopiesToBothFoldersWhenTheAppCloses() throws IOException {
        new Parts().second.useSecondFolder(drive);
        clock = Clock.fixed(NOW.plus(Duration.ofHours(9)), ZoneOffset.UTC);
        var parts = new Parts();
        var schedule = new BackupSchedule(parts.backup, parts.second, parts.properties);

        schedule.start();
        schedule.stop();

        assertThat(schedule.isRunning()).isFalse();
        assertThat(fileNames(backups)).containsExactly("twister-20261225-190000-000-exit.db");
        assertThat(fileNames(drive)).containsExactly("twister-20261225-190000-000-exit.db");
    }

    private static void assertRefused(SecondBackupFolder second, Path folder, String key) {
        assertThatThrownBy(() -> second.useSecondFolder(folder))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        refused -> assertThat(refused.messageKey()).isEqualTo(key));
    }

    private static List<String> fileNames(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).toList();
        }
    }

    /** As one start of the app wires them, over the files of the starts before. */
    private final class Parts {

        final BackupProperties properties = new BackupProperties(
                backups, null, dataFolder.resolve("backup.properties"), 14, 9, true, true, Duration.ZERO);
        final BackupState state = new BackupState(properties.stateFile());
        final SqliteBackup backup = new SqliteBackup(dataSource, clock, properties, state);
        final SecondBackupFolder second = new SecondBackupFolder(backup, state, clock, properties);
    }
}

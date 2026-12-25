package com.twister.persistence.shared.backup;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * Copies the database every {@link BackupProperties#interval()} while the app runs and once more when it closes, and
 * brings the copies to the {@link SecondBackupFolder} each time and after the start. Runs on its own daemon thread, so a library does not have to switch on Spring's scheduling for the app. Lifecycle beans
 * stop before the data source closes, so the last copy still has it.
 */
class BackupSchedule implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(BackupSchedule.class);

    // A network drive that does not answer must not keep the closed app running.
    private static final Duration SECOND_FOLDER_ON_EXIT = Duration.ofSeconds(30);

    private final SqliteBackup backup;
    private final SecondBackupFolder second;
    private final BackupProperties properties;
    private ScheduledExecutorService executor;

    BackupSchedule(SqliteBackup backup, SecondBackupFolder second, BackupProperties properties) {
        this.backup = backup;
        this.second = second;
        this.properties = properties;
    }

    @Override
    public synchronized void start() {
        if (executor != null) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "twister-backup");
            thread.setDaemon(true);
            return thread;
        });
        // The copy made at the start, before the migrations.
        executor.execute(second::update);
        long every = properties.interval().toMillis();
        if (every > 0) {
            executor.scheduleAtFixedRate(
                    () -> {
                        backup.create("daily");
                        second.update();
                    },
                    every,
                    every,
                    TimeUnit.MILLISECONDS);
        }
    }

    @Override
    public synchronized void stop() {
        if (executor == null) {
            return;
        }
        if (properties.onExit()) {
            backup.create("exit");
            updateSecondFolder();
        }
        executor.shutdownNow();
        executor = null;
    }

    private void updateSecondFolder() {
        try {
            executor.submit(second::update).get(SECOND_FOLDER_ON_EXIT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            log.warn("The second backup folder did not answer in {}", SECOND_FOLDER_ON_EXIT);
        } catch (ExecutionException e) {
            log.warn("Could not bring the copies to the second folder", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return executor != null;
    }
}

package com.twister.persistence.shared.backup;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.context.SmartLifecycle;

/**
 * Copies the database every {@link BackupProperties#interval()} while the app runs and once more when it closes. Runs
 * on its own daemon thread, so a library does not have to switch on Spring's scheduling for the app. Lifecycle beans
 * stop before the data source closes, so the last copy still has it.
 */
public class BackupSchedule implements SmartLifecycle {

    private final SqliteBackup backup;
    private final BackupProperties properties;
    private ScheduledExecutorService executor;

    public BackupSchedule(SqliteBackup backup, BackupProperties properties) {
        this.backup = backup;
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
        long every = properties.interval().toMillis();
        if (every > 0) {
            executor.scheduleAtFixedRate(() -> backup.create("daily"), every, every, TimeUnit.MILLISECONDS);
        }
    }

    @Override
    public synchronized void stop() {
        if (executor == null) {
            return;
        }
        executor.shutdownNow();
        executor = null;
        if (properties.onExit()) {
            backup.create("exit");
        }
    }

    @Override
    public synchronized boolean isRunning() {
        return executor != null;
    }
}

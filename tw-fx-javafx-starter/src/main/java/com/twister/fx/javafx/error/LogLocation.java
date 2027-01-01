package com.twister.fx.javafx.error;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.LogFile;
import org.springframework.core.env.PropertyResolver;

/**
 * Where the log is, for a user who has to send it to somebody.
 *
 * @param file {@code null} if the application logs to the console only
 */
public record LogLocation(Path file) {

    private static final Logger log = LoggerFactory.getLogger(LogLocation.class);

    /** The file that Boot logs to, from {@code logging.file.name} or {@code logging.file.path}. */
    public static LogLocation of(PropertyResolver environment) {
        LogFile configured = LogFile.get(environment);
        return new LogLocation(
                configured == null ? null : Path.of(configured.toString()).toAbsolutePath());
    }

    /** Opens the folder of the file in the file manager, without waiting for it. */
    public void openFolder() {
        if (file == null) {
            return;
        }
        // The system may take its time, and the FX thread must not wait.
        Thread.ofPlatform().daemon().name("open-log-folder").start(() -> {
            try {
                Desktop.getDesktop().open(file.getParent().toFile());
            } catch (IOException | RuntimeException e) {
                log.warn("Could not open the folder of {}", file, e);
            }
        });
    }
}

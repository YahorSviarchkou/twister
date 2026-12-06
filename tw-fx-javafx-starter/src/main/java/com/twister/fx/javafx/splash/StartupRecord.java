package com.twister.fx.javafx.splash;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.OptionalInt;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The number of startup steps of the last successful start, in a properties file. */
public final class StartupRecord {

    private static final Logger log = LoggerFactory.getLogger(StartupRecord.class);
    private static final String STEPS = "steps";

    private final Path file;

    public StartupRecord(Path file) {
        this.file = file;
    }

    /** Empty on the first start, and when the file cannot be read: the splash then has nothing to measure against. */
    public OptionalInt read() {
        var properties = new Properties();
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(in);
            int steps = Integer.parseInt(properties.getProperty(STEPS, "0").trim());
            return steps > 0 ? OptionalInt.of(steps) : OptionalInt.empty();
        } catch (NoSuchFileException e) {
            return OptionalInt.empty();
        } catch (IOException | IllegalArgumentException e) {
            log.debug("Ignoring the startup record {}", file, e);
            return OptionalInt.empty();
        }
    }

    /** Only a less exact bar next time if it fails, so the start goes on. */
    public void write(int steps) {
        var properties = new Properties();
        properties.setProperty(STEPS, Integer.toString(steps));
        try {
            Path folder = file.toAbsolutePath().getParent();
            if (folder != null) {
                Files.createDirectories(folder);
            }
            try (Writer out = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                properties.store(out, "Startup steps of the last successful start");
            }
        } catch (IOException e) {
            log.warn("Cannot write the startup record {}", file, e);
        }
    }
}

package com.twister.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.fx.javafx.StartRefusedException;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

/**
 * The other instance runs in a child JVM ({@link DataFolderLockHolder}): that is the real case, and locks of the
 * operating system belong to the process, so a second lock within one JVM tells nothing about it.
 */
@Timeout(60)
class DataFolderLockTest {

    @TempDir
    Path folder;

    private final List<Process> holders = new ArrayList<>();

    @AfterEach
    void stopHolders() throws InterruptedException {
        for (Process holder : holders) {
            holder.destroyForcibly().waitFor();
        }
    }

    @Test
    void aFolderThatAnotherProcessHoldsIsRefusedUnderAnySpelling() throws Exception {
        assertThat(startHolder(folder)).isEqualTo("LOCKED");

        assertThat(DataFolderLock.tryAcquire(folder)).isEmpty();
        Path otherSpelling = folder.resolve("..").resolve(folder.getFileName());
        assertThat(DataFolderLock.tryAcquire(otherSpelling)).isEmpty();
        assertThat(DataFolderLock.holdForProcess(otherSpelling)).isFalse();
    }

    @Test
    void anotherProcessIsRefusedUntilTheLockIsClosed() throws Exception {
        try (var lock = DataFolderLock.tryAcquire(folder).orElseThrow()) {
            assertThat(startHolder(folder)).isEqualTo("REFUSED");
        }

        assertThat(startHolder(folder)).isEqualTo("LOCKED");
    }

    @Test
    void aCrashedProcessLeavesTheFolderFree() throws Exception {
        assertThat(startHolder(folder)).isEqualTo("LOCKED");

        holders.getFirst().destroyForcibly().waitFor();

        try (var lock = DataFolderLock.tryAcquire(folder).orElseThrow()) {
            assertThat(lock.folder()).isEqualTo(folder.toRealPath());
        }
    }

    @Test
    void differentFoldersDoNotShareTheLock() throws Exception {
        Path first = Files.createDirectory(folder.resolve("first"));
        Path second = Files.createDirectory(folder.resolve("second"));
        assertThat(startHolder(first)).isEqualTo("LOCKED");

        try (var lock = DataFolderLock.tryAcquire(second).orElseThrow()) {
            assertThat(lock.folder()).isEqualTo(second.toRealPath());
        }
    }

    @Test
    void theStartIsRefusedWithTheFolderInTheSelectedLanguage() throws Exception {
        assertThat(startHolder(folder)).isEqualTo("LOCKED");
        var environment = new MockEnvironment()
                .withProperty("twister.data-dir", folder.toString())
                .withProperty("spring.application.name", "Twister")
                .withProperty("twister.javafx.locale", "ru_RU");

        assertThatThrownBy(() -> new DataDirectoryEnvironmentPostProcessor()
                        .postProcessEnvironment(environment, new SpringApplication()))
                .isInstanceOfSatisfying(StartRefusedException.class, refused -> {
                    assertThat(refused.title()).isEqualTo("Twister");
                    assertThat(refused.getMessage())
                            .isEqualTo("Twister уже работает с этой папкой данных:\n" + folder.toAbsolutePath());
                });
    }

    /** Starts another process on {@code target} and returns what it found. */
    private String startHolder(Path target) throws IOException, URISyntaxException, InterruptedException {
        var classpath =
                String.join(File.pathSeparator, location(DataFolderLock.class), location(DataFolderLockHolder.class));
        var process = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-cp",
                        classpath,
                        DataFolderLockHolder.class.getName(),
                        target.toString())
                .redirectErrorStream(true)
                .start();
        holders.add(process);
        var output = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        var lines = new StringBuilder();
        for (String line = output.readLine(); line != null; line = output.readLine()) {
            if (line.equals("LOCKED") || line.equals("REFUSED")) {
                return line;
            }
            lines.append(line).append('\n');
        }
        process.waitFor(10, TimeUnit.SECONDS);
        throw new AssertionError("The other process ended without an answer:\n" + lines);
    }

    private static String location(Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toString();
    }
}

package com.twister.desktop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.fx.javafx.StartRefusedException;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

/**
 * The other instance runs in a child JVM ({@link DataFolderLockHolder}): that is the real case, and locks of the
 * operating system belong to the process, so a second lock within one JVM tells nothing about it.
 */
class DataFolderLockTest {

    private static final long ANSWER_SECONDS = 30;
    private static final long EXIT_SECONDS = 10;

    @TempDir
    Path folder;

    private final List<Process> holders = new ArrayList<>();

    @AfterEach
    void stopHolders() throws InterruptedException {
        for (Process holder : holders) {
            kill(holder);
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

        kill(holders.getFirst());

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

        assertThatThrownBy(() -> postProcess(folder.toString()))
                .isInstanceOfSatisfying(StartRefusedException.class, refused -> {
                    assertThat(refused.title()).isEqualTo("Twister");
                    assertThat(refused.getMessage())
                            .isEqualTo("Twister уже работает с этой папкой данных:\n" + realPath(folder));
                });
    }

    // The database, the log and the backups must use the folder that is locked, whatever the spelling.
    @Test
    void theLockedFolderReplacesTheConfiguredSpelling() throws Exception {
        // Not a temporary folder: the lock stays until the test JVM ends, and Windows cannot delete a locked file.
        Path data = Files.createDirectories(Path.of("build/test-data/data-folder-lock"))
                .toAbsolutePath();
        String spelling = data.resolve("..").resolve(data.getFileName()).toString();

        var environment = postProcess(spelling);

        assertThat(environment.getProperty("twister.data-dir"))
                .isEqualTo(data.toRealPath().toString());
        assertThat(data.resolve(DataFolderLock.FILE_NAME)).exists();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "data", "data/twister"})
    void aRelativeFolderIsRefused(String configured) {
        assertRefusedAsNotAbsolute(configured);
    }

    // Read against the working folder of that drive, while the JDBC URL would read "D:/twister.db".
    @ParameterizedTest
    @EnabledOnOs(OS.WINDOWS)
    @ValueSource(strings = {"D:", "D:Twister", "\\Twister"})
    void aDriveRelativeFolderIsRefused(String configured) {
        assertRefusedAsNotAbsolute(configured);
    }

    @Test
    void aFolderThatCannotBeCreatedIsRefusedWithTheReason() throws IOException {
        Path file = Files.createFile(folder.resolve("not-a-folder"));

        assertThatThrownBy(() -> postProcess(file.toString()))
                .isInstanceOfSatisfying(
                        StartRefusedException.class,
                        refused -> assertThat(refused.getMessage())
                                .isEqualTo("Twister не может использовать папку данных: " + file
                                        + ". Проверьте, что она существует и в неё можно записывать."))
                .hasCauseInstanceOf(IOException.class);
    }

    private void assertRefusedAsNotAbsolute(String configured) {
        assertThatThrownBy(() -> postProcess(configured))
                .isInstanceOfSatisfying(
                        StartRefusedException.class,
                        refused -> assertThat(refused.getMessage())
                                .startsWith("Папка данных должна быть указана полным путём")
                                .contains("«" + configured + "»"));
    }

    private static MockEnvironment postProcess(String dataDir) {
        var environment = new MockEnvironment()
                .withProperty("twister.data-dir", dataDir)
                .withProperty("spring.application.name", "Twister")
                .withProperty("twister.javafx.locale", "ru_RU");
        new DataDirectoryEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());
        return environment;
    }

    private static Path realPath(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Starts another process on {@code target} and returns what it found, within a deadline. */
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
        var output = new StringBuffer();
        // On a thread of its own: readLine() blocks until the child writes, which it may never do.
        var answer = CompletableFuture.supplyAsync(() -> readAnswer(process, output));
        try {
            String found = answer.get(ANSWER_SECONDS, TimeUnit.SECONDS);
            if (found == null) {
                throw new AssertionError("The other process ended without an answer:\n" + output);
            }
            return found;
        } catch (TimeoutException | ExecutionException e) {
            kill(process);
            throw new AssertionError("The other process gave no answer:\n" + output, e);
        }
    }

    private static String readAnswer(Process process, StringBuffer output) {
        var reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        try {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.equals("LOCKED") || line.equals("REFUSED")) {
                    return line;
                }
                output.append(line).append('\n');
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void kill(Process process) throws InterruptedException {
        if (!process.destroyForcibly().waitFor(EXIT_SECONDS, TimeUnit.SECONDS)) {
            throw new AssertionError("The other process did not end: " + process.pid());
        }
    }

    private static String location(Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toString();
    }
}

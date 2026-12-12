package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.domain.shared.DomainException;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.workshop.WorkshopSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.AbstractQueuedSynchronizer;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * Read-write transactions of the assembled app run one at a time (TW-46): the real datasource, pool and JPA
 * transaction manager, with a short lock timeout. In WAL mode two overlapping transactions that read and then write
 * would fail the second one with {@code SQLITE_BUSY_SNAPSHOT}; here the second waits for the first to end.
 */
@SpringBootTest(
        classes = {TwisterDesktopApplication.class, SerialTransactionsTest.Writers.class},
        properties = {"twister.data-dir=" + SerialTransactionsTest.DATA_DIR, "twister.transactions.lock-timeout=1s"})
class SerialTransactionsTest {

    static final String DATA_DIR = "build/test-data/serial-transactions";
    private static final long WAIT_SECONDS = 10;

    @Autowired
    private RenameWorkshop rename;

    @Autowired
    private WorkshopSettings settings;

    @Autowired
    private ApplicationContext context;

    @BeforeAll
    static void emptyDataFolder() throws IOException {
        Path folder = Path.of(DATA_DIR);
        if (Files.exists(folder)) {
            try (Stream<Path> paths = Files.walk(folder)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    @BeforeEach
    void setUpWorkshop() {
        if (settings.load().version() == 0) {
            settings.save(workshop("Start", 0));
        }
    }

    @Test
    void anOverlappingWriterReadsOnlyAfterTheFirstCommits() throws Exception {
        var firstRead = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        var secondSaw = new AtomicLong();

        var first = writer(() -> rename.handle("First", () -> {
            firstRead.countDown();
            await(releaseFirst);
        }));
        await(firstRead);
        long before = settings.load().version();
        var second = writer(() ->
                rename.handle("Second", () -> secondSaw.set(settings.load().version())));
        awaitWaitingForTheLock(second);
        releaseFirst.countDown();

        assertThat(first.result().get(WAIT_SECONDS, TimeUnit.SECONDS).version()).isEqualTo(before + 1);
        assertThat(second.result().get(WAIT_SECONDS, TimeUnit.SECONDS).version())
                .isEqualTo(before + 2);
        assertThat(secondSaw.get()).as("version the second writer read").isEqualTo(before + 1);
        assertThat(settings.load().details().name()).isEqualTo("Second");
    }

    @Test
    void aWriterThatWaitsTooLongIsToldTheDatabaseIsBusyAndThePoolStaysUsable() throws Exception {
        var firstRead = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);

        var first = writer(() -> rename.handle("Held", () -> {
            firstRead.countDown();
            await(releaseFirst);
        }));
        await(firstRead);
        // Read-only transactions do not wait for the writer.
        assertThat(settings.load().details().name()).isNotEqualTo("Held");
        var second = writer(() -> rename.handle("Too late", () -> {}));
        Throwable busy = catchThrowable(() -> second.result().get(WAIT_SECONDS, TimeUnit.SECONDS));
        releaseFirst.countDown();
        first.result().get(WAIT_SECONDS, TimeUnit.SECONDS);

        assertThat(busy)
                .cause()
                .isInstanceOfSatisfying(
                        DomainException.class,
                        refused -> assertThat(refused.messageKey()).isEqualTo("database.busy"));
        assertThat(context.getMessage("database.busy", null, Locale.ENGLISH))
                .isEqualTo("The database is busy. Please try again.");
        assertThat(context.getMessage("database.busy", null, Locale.of("ru")))
                .isNotEqualTo(context.getMessage("database.busy", null, Locale.ENGLISH));

        Workshop committed = rename.handle("After", () -> {});
        assertThat(settings.load()).isEqualTo(committed);
        assertThatThrownBy(() -> rename.handleAndFail("Rolled back")).isInstanceOf(IllegalStateException.class);
        assertThat(settings.load()).isEqualTo(committed);
    }

    @Test
    void aTransactionInsideAnotherOnTheSameThreadDoesNotWaitForItself() throws Exception {
        long before = settings.load().version();

        var outer = writer(() -> rename.handle("Outer", () -> rename.handle("Inner", () -> {})));

        assertThatThrownBy(() -> outer.result().get(WAIT_SECONDS, TimeUnit.SECONDS))
                .as("the outer save after the inner one is stale, not busy")
                .cause()
                .isInstanceOfSatisfying(
                        DomainException.class,
                        refused -> assertThat(refused.messageKey()).isEqualTo("workshop.stale"));
        // The inner use case joined the outer transaction, so the stale save rolled both back.
        assertThat(settings.load().version()).isEqualTo(before);
    }

    private static Writer writer(Supplier<Workshop> work) {
        var result = new CompletableFuture<Workshop>();
        Thread thread = Thread.ofPlatform().start(() -> {
            try {
                result.complete(work.get());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        });
        return new Writer(thread, result);
    }

    // Polls until the thread parks on the lock of the transaction manager; the pool and SQLite never park on one.
    private static void awaitWaitingForTheLock(Writer writer) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!(LockSupport.getBlocker(writer.thread()) instanceof AbstractQueuedSynchronizer)) {
            assertThat(writer.result()).as("second writer still running").isNotDone();
            assertThat(System.nanoTime()).as("second writer waits for the lock").isLessThan(deadline);
            Thread.sleep(5);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(WAIT_SECONDS, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private static Workshop workshop(String name, long version) {
        return new Workshop(new WorkshopDetails(name, null, null, null, null, null, null), PaperFormat.A4, version);
    }

    private record Writer(Thread thread, CompletableFuture<Workshop> result) {}

    /** A use case that reads the workshop, then saves it under a new name: the shape that conflicts in WAL mode. */
    @UseCase
    static class RenameWorkshop {

        private final WorkshopSettings settings;

        RenameWorkshop(WorkshopSettings settings) {
            this.settings = settings;
        }

        public Workshop handle(String name, Runnable afterRead) {
            Workshop current = settings.load();
            afterRead.run();
            settings.save(workshop(name, current.version()));
            return settings.load();
        }

        public Workshop handleAndFail(String name) {
            handle(name, () -> {});
            throw new IllegalStateException("fails after the save");
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Writers {

        @Bean
        RenameWorkshop renameWorkshop(WorkshopSettings settings) {
            return new RenameWorkshop(settings);
        }
    }
}

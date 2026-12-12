package com.twister.persistence.workshop;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.persistence.SqliteTestDatabase;
import com.twister.workflow.shared.StaleDataException;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;

class SqliteWriterConcurrencyTest {

    @TempDir
    Path folder;

    @Test
    void immediateTransactionWaitsBeforeReadingAndRejectsTheOutdatedEdit() {
        String url = SqliteTestDatabase.url(folder.resolve("twister.db"));

        assertThat(conflictingSave(url, false))
                .cause()
                .isInstanceOfSatisfying(
                        StaleDataException.class,
                        failure -> assertThat(failure.messageKey()).isEqualTo("workshop.stale"));
    }

    @Test
    void deferredTransactionCannotWriteAfterAnotherWriterCommits() {
        String url = SqliteTestDatabase.url(folder.resolve("twister.db")).replace("&transaction_mode=IMMEDIATE", "");

        assertThat(conflictingSave(url, true))
                .rootCause()
                .isInstanceOfSatisfying(
                        SQLiteException.class,
                        failure -> assertThat(failure.getResultCode()).isEqualTo(SQLiteErrorCode.SQLITE_BUSY_SNAPSHOT));
    }

    private ExecutionException conflictingSave(String url, boolean secondReadsBeforeCommit) {
        var dataSource = new DriverManagerDataSource(url);
        Flyway.configure().dataSource(dataSource).load().migrate();
        var settings = new JdbcWorkshopSettings(dataSource);
        var transactions = new TransactionTemplate(new JdbcTransactionManager(dataSource));
        settings.save(workshop("Original", 0));
        Workshop secondEdit = workshop("Second edit", settings.load().version());

        var secondStarting = new CountDownLatch(1);
        var secondRead = new CountDownLatch(1);
        var firstFinished = new CountDownLatch(1);
        try (var worker = Executors.newSingleThreadExecutor()) {
            Future<?> second;
            try {
                second = transactions.execute(first -> {
                    Workshop original = settings.load();
                    Future<?> edit = worker.submit(() -> {
                        secondStarting.countDown();
                        transactions.executeWithoutResult(transaction -> {
                            long readVersion = settings.load().version();
                            secondRead.countDown();
                            if (secondReadsBeforeCommit) {
                                assertThat(await(firstFinished, 10, SECONDS))
                                        .as("first save finished")
                                        .isTrue();
                            }
                            assertThat(readVersion)
                                    .isEqualTo(secondReadsBeforeCommit ? original.version() : original.version() + 1);
                            settings.save(secondEdit);
                        });
                    });

                    assertThat(await(secondStarting, 10, SECONDS))
                            .as("second save started")
                            .isTrue();
                    // DEFERRED lets both transactions read the old version before the first saves. IMMEDIATE moves
                    // the wait to the second BEGIN, so waiting for its read here would prevent either from progressing.
                    if (secondReadsBeforeCommit) {
                        assertThat(await(secondRead, 10, SECONDS))
                                .as("second transaction read")
                                .isTrue();
                    } else {
                        assertThat(await(secondRead, 300, MILLISECONDS))
                                .as("second transaction read")
                                .isFalse();
                    }
                    settings.save(workshop("First edit", original.version()));
                    return edit;
                });
            } finally {
                firstFinished.countDown();
            }
            ExecutionException failure = assertThrows(ExecutionException.class, () -> second.get(10, SECONDS));
            assertThat(settings.load()).isEqualTo(workshop("First edit", 2));
            return failure;
        }
    }

    private static boolean await(CountDownLatch latch, long timeout, TimeUnit unit) {
        try {
            return latch.await(timeout, unit);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private static Workshop workshop(String name, long version) {
        var details = new WorkshopDetails(name, null, null, null, null, null, null);
        return new Workshop(details, PaperFormat.A4, version);
    }
}

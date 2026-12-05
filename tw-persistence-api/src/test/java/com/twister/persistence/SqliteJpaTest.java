package com.twister.persistence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.ContextConfiguration;

/**
 * Repository tests on a real SQLite file with the production migrations (tw-docs/adr/0009). Every test runs in a
 * transaction that is rolled back. An annotation, not a base class, so that a test can extend a port contract.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@DataJpaTest(properties = {"spring.flyway.enabled=true", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(initializers = SqliteJpaTest.Database.class)
public @interface SqliteJpaTest {

    /**
     * One file for the whole run, in the build folder: the cached Spring context outlives a test class, so a {@code
     * TempDir} of one class would be gone for the next.
     */
    class Database implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        private static final Path FILE = createFolder().resolve("twister.db");

        @Override
        public void initialize(ConfigurableApplicationContext context) {
            // The settings of the desktop app.
            TestPropertyValues.of("spring.datasource.url=jdbc:sqlite:" + FILE
                            + "?foreign_keys=on&journal_mode=WAL&busy_timeout=5000")
                    .applyTo(context);
        }

        private static Path createFolder() {
            try {
                Path build = Files.createDirectories(Path.of("build", "sqlite-tests"));
                return Files.createTempDirectory(build, "run-");
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }
}

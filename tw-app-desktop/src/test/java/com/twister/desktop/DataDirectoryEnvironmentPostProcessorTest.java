package com.twister.desktop;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.core.ContextBase;
import ch.qos.logback.core.rolling.helper.FileNamePattern;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class DataDirectoryEnvironmentPostProcessorTest {

    private static final String OLD_LOGS = "logging.logback.rollingpolicy.file-name-pattern";

    @TempDir
    Path folder;

    @Test
    void aPercentSignInTheFolderStaysInTheNamesOfOldLogs() throws Exception {
        var environment = prepared("100% (my data) 5%d");

        var pattern = new FileNamePattern(environment.getProperty(OLD_LOGS), new ContextBase());

        String expected = folder.toRealPath()
                .resolve("100% (my data) 5%d")
                .resolve("twister.log")
                .toString()
                .replace('\\', '/');
        assertThat(pattern.convertMultipleArguments(Instant.parse("2027-01-01T12:00:00Z"), 0))
                .isEqualTo(expected + ".2027-01-01.0.gz");
    }

    @Test
    void anOrdinaryFolderKeepsTheNamesOfBoot() {
        assertThat(prepared("Twister").containsProperty(OLD_LOGS)).isFalse();
    }

    private StandardEnvironment prepared(String name) {
        var environment = new StandardEnvironment();
        environment
                .getPropertySources()
                .addFirst(new MapPropertySource(
                        "test",
                        Map.of(
                                "twister.data-dir",
                                folder.resolve(name).toString(),
                                "logging.file.name",
                                "${twister.data-dir}/twister.log")));
        new DataDirectoryEnvironmentPostProcessor().postProcessEnvironment(environment, new SpringApplication());
        return environment;
    }
}

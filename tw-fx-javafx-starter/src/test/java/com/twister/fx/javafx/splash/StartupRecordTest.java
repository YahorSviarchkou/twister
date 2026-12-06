package com.twister.fx.javafx.splash;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StartupRecordTest {

    @TempDir
    Path folder;

    @Test
    void thereIsNothingBeforeTheFirstStart() {
        assertThat(new StartupRecord(folder.resolve("startup.properties")).read())
                .isEmpty();
    }

    @Test
    void theNextStartReadsTheStepsOfTheLastOne() {
        Path file = folder.resolve("app/startup.properties");

        new StartupRecord(file).write(812);
        new StartupRecord(file).write(845);

        assertThat(new StartupRecord(file).read()).hasValue(845);
    }

    @Test
    void aDamagedRecordCountsAsNone() throws Exception {
        Path file = folder.resolve("startup.properties");
        Files.writeString(file, "steps=many\n");

        assertThat(new StartupRecord(file).read()).isEmpty();
    }
}

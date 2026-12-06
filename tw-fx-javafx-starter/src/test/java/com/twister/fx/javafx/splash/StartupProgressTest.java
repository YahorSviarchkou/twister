package com.twister.fx.javafx.splash;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StartupProgressTest {

    private final StartupProgress progress = new StartupProgress();

    @Test
    void theFirstStartHasNothingToMeasureAgainst() {
        steps(40);

        assertThat(progress.fraction()).isEqualTo(StartupProgress.INDETERMINATE);
        assertThat(progress.steps()).isEqualTo(40);
    }

    @Test
    void measuresTheStepsAgainstTheLastStart() {
        progress.expect(200);

        steps(50);

        assertThat(progress.fraction()).isEqualTo(0.25);
    }

    @Test
    void staysBelowTheEndUntilReadyEvenWhenTheStartTakesMoreSteps() {
        progress.expect(100);

        steps(100);
        assertThat(progress.fraction()).isEqualTo(StartupProgress.MOST_BEFORE_READY);
        steps(30);
        assertThat(progress.fraction()).isEqualTo(StartupProgress.MOST_BEFORE_READY);

        progress.ready();
        assertThat(progress.fraction()).isEqualTo(1);
    }

    @Test
    void aFirstStartEndsFullToo() {
        steps(10);

        progress.ready();

        assertThat(progress.fraction()).isEqualTo(1);
    }

    @Test
    void anEmptyRecordKeepsItIndeterminate() {
        progress.expect(0);

        assertThat(progress.fraction()).isEqualTo(StartupProgress.INDETERMINATE);
    }

    private void steps(int count) {
        for (int i = 0; i < count; i++) {
            progress.step();
        }
    }
}

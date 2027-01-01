package com.twister.desktop.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.shared.DomainException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OperationTest {

    private final HeldBackground held = new HeldBackground();
    private final Operation operation = new Operation(held);
    private final List<String> log = new ArrayList<>();

    @Test
    void aSecondStartDoesNothingUntilTheFirstEnds() {
        start("first");
        start("second");
        assertThat(held.waiting()).isOne();
        assertThat(operation.isRunning()).isTrue();

        held.finishAll();
        assertThat(operation.isRunning()).isFalse();
        start("third");
        held.finishAll();

        assertThat(log).containsExactly("first", "third");
    }

    @Test
    void everyOutcomeReleasesIt() {
        operation.run(
                () -> {
                    throw new DomainException("some.key");
                },
                done -> log.add("done"),
                refused -> log.add(refused.messageKey() + " " + operation.isRunning()));
        held.finishAll();
        assertThat(log).as("released before the callback").containsExactly("some.key false");

        var failing = new Operation(new FailingBackground());
        failing.run(() -> "x", log::add, refused -> {});
        assertThat(failing.isRunning()).isFalse();
    }

    @Test
    void workThatWasAbandonedDoesNotReleaseTheNext() {
        start("old");
        operation.abandon();
        start("new");

        held.finishNext();
        assertThat(operation.isRunning()).isTrue();
        held.finishNext();

        assertThat(operation.isRunning()).isFalse();
        assertThat(log).containsExactly("old", "new");
    }

    private void start(String name) {
        operation.run(() -> name, log::add, refused -> {});
    }
}

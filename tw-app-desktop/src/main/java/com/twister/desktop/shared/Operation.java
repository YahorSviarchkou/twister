package com.twister.desktop.shared;

import com.twister.domain.shared.DomainException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;

/**
 * Work that must not start twice, such as storing a form: while it runs, starting it again does nothing, and every
 * outcome, an unexpected failure included, lets the person try again or leave. Buttons and windows follow
 * {@link #runningProperty()}. Used on the FX thread only.
 */
public final class Operation {

    private final Background background;
    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper();

    public Operation(Background background) {
        this.background = background;
    }

    /** Runs the work unless one is running; the operation is released before the callbacks run. */
    public <T> void run(
            Supplier<? extends T> work, Consumer<? super T> onDone, Consumer<? super DomainException> onRefused) {
        if (running.get()) {
            return;
        }
        running.set(true);
        background.run(
                work,
                done -> {
                    release();
                    onDone.accept(done);
                },
                refused -> {
                    release();
                    onRefused.accept(refused);
                },
                () -> release());
    }

    public boolean isRunning() {
        return running.get();
    }

    public ReadOnlyBooleanProperty runningProperty() {
        return running.getReadOnlyProperty();
    }

    private void release() {
        running.set(false);
    }
}

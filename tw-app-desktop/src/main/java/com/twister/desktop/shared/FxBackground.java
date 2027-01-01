package com.twister.desktop.shared;

import com.twister.domain.shared.DomainException;
import com.twister.fx.javafx.concurrent.FxTasks;
import com.twister.fx.javafx.error.FxErrorHandler;
import com.twister.workflow.access.NotSignedInException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/** {@link Background} on virtual threads through {@link FxTasks}. */
@Component
class FxBackground implements Background {

    private final FxTasks tasks;
    private final FxErrorHandler errors;

    FxBackground(FxTasks tasks, FxErrorHandler errors) {
        this.tasks = tasks;
        this.errors = errors;
    }

    @Override
    public <T> void run(
            Supplier<? extends T> work, Consumer<? super T> onDone, Consumer<? super DomainException> onRefused) {
        run(work, onDone, onRefused, () -> {});
    }

    @Override
    public <T> void run(
            Supplier<? extends T> work,
            Consumer<? super T> onDone,
            Consumer<? super DomainException> onRefused,
            Runnable onFailed) {
        tasks.run(work, onDone, error -> {
            if (error instanceof NotSignedInException) {
                // The person signed out while it ran: nobody is left to tell, least of all the next one.
                onFailed.run();
            } else if (error instanceof DomainException refused) {
                onRefused.accept(refused);
            } else {
                errors.handle(error);
                onFailed.run();
            }
        });
    }
}

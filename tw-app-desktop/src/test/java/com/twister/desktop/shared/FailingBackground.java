package com.twister.desktop.shared;

import com.twister.domain.shared.DomainException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Fails every work with an error that is not a business rule, after the unexpected-error dialog would show. */
public class FailingBackground implements Background {

    @Override
    public <T> void run(
            Supplier<? extends T> work, Consumer<? super T> onDone, Consumer<? super DomainException> onRefused) {}

    @Override
    public <T> void run(
            Supplier<? extends T> work,
            Consumer<? super T> onDone,
            Consumer<? super DomainException> onRefused,
            Runnable onFailed) {
        onFailed.run();
    }
}

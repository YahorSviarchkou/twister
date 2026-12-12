package com.twister.desktop.shared;

import com.twister.domain.shared.DomainException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Runs use cases off the FX thread for view models, which tests run without one. The callbacks come back on the FX
 * thread.
 */
public interface Background {

    /**
     * @param onRefused receives a broken business rule, to show its message key; any other failure goes to the
     *     unexpected-error dialog
     */
    <T> void run(Supplier<? extends T> work, Consumer<? super T> onDone, Consumer<? super DomainException> onRefused);

    /**
     * Like {@link #run(Supplier, Consumer, Consumer)}, and {@code onFailed} runs after any other failure, so a screen
     * that waits for the work can let the person try again or leave.
     */
    default <T> void run(
            Supplier<? extends T> work,
            Consumer<? super T> onDone,
            Consumer<? super DomainException> onRefused,
            Runnable onFailed) {
        run(work, onDone, onRefused);
    }
}

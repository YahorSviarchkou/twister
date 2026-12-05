package com.twister.desktop.shared;

import com.twister.domain.shared.DomainException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Runs the work and its callback at once on the test thread. */
public class DirectBackground implements Background {

    @Override
    public <T> void run(
            Supplier<? extends T> work, Consumer<? super T> onDone, Consumer<? super DomainException> onRefused) {
        T result;
        try {
            result = work.get();
        } catch (DomainException refused) {
            onRefused.accept(refused);
            return;
        }
        onDone.accept(result);
    }
}

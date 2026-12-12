package com.twister.desktop.shared;

import com.twister.domain.shared.DomainException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Runs the work at once but keeps its answer until the test delivers it, as a worker that is done but not heard. */
public class DeferredBackground implements Background {

    private final Deque<Runnable> answers = new ArrayDeque<>();

    @Override
    public <T> void run(
            Supplier<? extends T> work, Consumer<? super T> onDone, Consumer<? super DomainException> onRefused) {
        try {
            T result = work.get();
            answers.add(() -> onDone.accept(result));
        } catch (DomainException refused) {
            answers.add(() -> onRefused.accept(refused));
        }
    }

    public void deliverAll() {
        while (!answers.isEmpty()) {
            answers.removeFirst().run();
        }
    }
}

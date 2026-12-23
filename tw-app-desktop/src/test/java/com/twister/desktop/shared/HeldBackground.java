package com.twister.desktop.shared;

import com.twister.domain.shared.DomainException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Keeps the work until the test finishes it, as a slow database would. */
public class HeldBackground implements Background {

    private final Deque<Runnable> held = new ArrayDeque<>();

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
        held.add(() -> new DirectBackground().run(work, onDone, onRefused, onFailed));
    }

    public int waiting() {
        return held.size();
    }

    public void finishNext() {
        held.removeFirst().run();
    }

    public void finishLast() {
        held.removeLast().run();
    }

    public void finishAll() {
        while (!held.isEmpty()) {
            finishNext();
        }
    }
}

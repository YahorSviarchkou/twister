package com.twister.desktop.access;

import com.twister.domain.access.Actor;
import com.twister.fx.javafx.concurrent.FxThread;
import com.twister.workflow.access.NotSignedInException;
import com.twister.workflow.shared.CurrentActor;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import org.springframework.stereotype.Component;

/**
 * The person at the shared PC (tw-docs/adr/0010). Use cases read it from any thread; screens watch {@link
 * #actorProperty()}, which changes on the FX thread only.
 */
@Component
public class DesktopSession implements CurrentActor {

    private final AtomicReference<Actor> actor = new AtomicReference<>();
    private final ReadOnlyObjectWrapper<Actor> actorProperty = new ReadOnlyObjectWrapper<>();
    private final Consumer<Runnable> onFxThread;

    public DesktopSession() {
        this(FxThread::run);
    }

    /** For view model tests, which run without the FX toolkit; the shell's are in another package. */
    public DesktopSession(Consumer<Runnable> onFxThread) {
        this.onFxThread = onFxThread;
    }

    /** @throws NotSignedInException while the app is locked */
    @Override
    public Actor current() {
        Actor current = actor.get();
        if (current == null) {
            throw new NotSignedInException();
        }
        return current;
    }

    public void signIn(Actor signedIn) {
        actor.set(signedIn);
        onFxThread.accept(() -> actorProperty.set(signedIn));
    }

    /** Hides everything behind the sign-in screen until someone signs in again. */
    public void lock() {
        actor.set(null);
        onFxThread.accept(() -> actorProperty.set(null));
    }

    public Optional<Actor> signedIn() {
        return Optional.ofNullable(actor.get());
    }

    /** The signed-in person, {@code null} while locked. */
    public ReadOnlyObjectProperty<Actor> actorProperty() {
        return actorProperty.getReadOnlyProperty();
    }
}

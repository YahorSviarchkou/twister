package com.twister.desktop.access;

import com.twister.domain.access.Actor;
import com.twister.fx.javafx.concurrent.FxThread;
import com.twister.workflow.access.NotSignedInException;
import com.twister.workflow.shared.CurrentActor;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyLongProperty;
import javafx.beans.property.ReadOnlyLongWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import org.springframework.stereotype.Component;

/**
 * The person at the shared PC (tw-docs/adr/0010). Use cases read it from any thread; screens watch {@link
 * #actorProperty()}, which changes on the FX thread only.
 *
 * <p>Every sign-in and lock starts a new generation. Work started for one person checks {@link #isCurrent} before it
 * shows its result, so a late answer never reaches the next person; windows that show secrets close when the
 * generation changes.
 */
@Component
public class DesktopSession implements CurrentActor {

    private final AtomicReference<State> state = new AtomicReference<>(new State(null, 0, false, false));
    private final ReadOnlyObjectWrapper<Actor> actorProperty = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyLongWrapper generationProperty = new ReadOnlyLongWrapper();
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
        Actor current = state.get().actor();
        if (current == null) {
            throw new NotSignedInException();
        }
        return current;
    }

    /** Someone signed in with their PIN, or set one while signing in. */
    public void signIn(Actor signedIn) {
        publish(state.updateAndGet(previous -> new State(signedIn, previous.generation() + 1, false, true)));
    }

    /**
     * Someone picked their name without a PIN; such a session ends once PIN sign-in is back on.
     *
     * @param hasPin whether the person has a PIN at all, so that the shell offers to set one if not
     */
    public void signInByName(Actor signedIn, boolean hasPin) {
        publish(state.updateAndGet(previous -> new State(signedIn, previous.generation() + 1, true, hasPin)));
    }

    /** Whether the signed-in person has a PIN; false while locked. */
    public boolean hasPin() {
        State now = state.get();
        return now.actor() != null && now.hasPin();
    }

    /**
     * Notes that the signed-in person has set their first PIN, unless someone signed in or out since {@code
     * generation}: the PIN is not the next person's.
     */
    public void pinSet(long generation) {
        state.updateAndGet(now -> now.generation() == generation && now.actor() != null
                ? new State(now.actor(), now.generation(), now.byName(), true)
                : now);
    }

    /** Whether the person at the PC got in by picking their name, without proving who they are. */
    public boolean signedInByName() {
        State now = state.get();
        return now.actor() != null && now.byName();
    }

    /** Hides everything behind the sign-in screen until someone signs in again. */
    public void lock() {
        publish(state.updateAndGet(previous -> new State(null, previous.generation() + 1, false, false)));
    }

    public Optional<Actor> signedIn() {
        return Optional.ofNullable(state.get().actor());
    }

    /** The generation now, to compare with {@link #isCurrent} when the work finishes. */
    public long generation() {
        return state.get().generation();
    }

    /** Whether nobody signed in or out since this generation began. */
    public boolean isCurrent(long generation) {
        return state.get().generation() == generation;
    }

    /** The signed-in person, {@code null} while locked. */
    public ReadOnlyObjectProperty<Actor> actorProperty() {
        return actorProperty.getReadOnlyProperty();
    }

    /** The generation of what {@link #actorProperty()} shows; it changes just before the actor does. */
    public ReadOnlyLongProperty generationProperty() {
        return generationProperty.getReadOnlyProperty();
    }

    private void publish(State next) {
        onFxThread.accept(() -> {
            generationProperty.set(next.generation());
            actorProperty.set(next.actor());
        });
    }

    private record State(Actor actor, long generation, boolean byName, boolean hasPin) {}
}

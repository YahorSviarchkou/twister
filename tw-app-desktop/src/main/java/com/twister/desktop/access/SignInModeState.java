package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.SignInMode;
import com.twister.workflow.access.ShowSignInMode;
import com.twister.workflow.access.ShowSignInModeHandler;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import org.springframework.stereotype.Component;

/**
 * How people sign in at this PC, as the desktop last read it (tw-docs/adr/0010): read again at every sign-in and set
 * at once when the owner switches it. Until the first read it is {@link SignInMode#PIN}, the stricter mode.
 */
@Component
public class SignInModeState {

    private final ShowSignInModeHandler show;
    private final Background background;
    private final ReadOnlyObjectWrapper<SignInMode> mode = new ReadOnlyObjectWrapper<>(SignInMode.PIN);

    public SignInModeState(ShowSignInModeHandler show, DesktopSession session, Background background) {
        this.show = show;
        this.background = background;
        session.actorProperty().addListener((observable, before, actor) -> {
            if (actor != null) {
                refresh();
            }
        });
    }

    /** Reads the stored mode again. */
    public void refresh() {
        background.run(() -> show.handle(new ShowSignInMode()), mode::set, refused -> {});
    }

    /** The owner switched the mode on this PC. */
    public void changed(SignInMode now) {
        mode.set(now);
    }

    public SignInMode mode() {
        return mode.get();
    }

    public ReadOnlyObjectProperty<SignInMode> modeProperty() {
        return mode.getReadOnlyProperty();
    }

    /** Whether the app locks after a while without input: only while a PIN guards the sign-in. */
    public boolean locksWhenIdle() {
        return mode.get() == SignInMode.PIN;
    }
}

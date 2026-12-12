package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.SignInMode;
import com.twister.workflow.access.ShowSignInMode;
import com.twister.workflow.access.ShowSignInModeHandler;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import org.springframework.stereotype.Component;

/**
 * How people sign in at this PC, as the desktop last read it (tw-docs/adr/0010): read again at every sign-in and set
 * at once when the owner switches it. Until the first read it is {@link SignInMode#PIN}, the stricter mode. Each value
 * comes with the version of the stored settings, so a read that finishes late cannot undo a newer switch.
 */
@Component
public class SignInModeState {

    private final ShowSignInModeHandler show;
    private final Background background;
    private final ReadOnlyObjectWrapper<SignInMode> mode = new ReadOnlyObjectWrapper<>(SignInMode.PIN);
    private long version = -1;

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
        background.run(() -> show.handle(new ShowSignInMode()), this::update, refused -> {});
    }

    /** Takes the stored settings unless a newer version is known already. */
    public void update(AccessSettings settings) {
        if (settings.version() >= version) {
            version = settings.version();
            mode.set(settings.mode());
        }
    }

    /** The owner switched the mode on this PC; the settings now have this version. */
    public void changed(SignInMode now, long settingsVersion) {
        update(new AccessSettings(now, settingsVersion));
    }

    /** The version of the settings the mode was read from, {@code -1} before the first read. */
    public long version() {
        return version;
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

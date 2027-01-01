package com.twister.desktop.shell;

import com.twister.desktop.access.DesktopSession;
import com.twister.fx.javafx.StageReadyEvent;
import com.twister.fx.javafx.navigation.Navigator;
import javafx.stage.WindowEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Asks before the main window closes over unsaved input. A locked app closes at once: nobody is there to answer. */
@Component
class CloseGuard {

    private final Navigator navigator;
    private final DesktopSession session;

    CloseGuard(Navigator navigator, DesktopSession session) {
        this.navigator = navigator;
        this.session = session;
    }

    @EventListener
    void guard(StageReadyEvent event) {
        event.stage().addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, request -> {
            if (session.signedIn().isPresent() && !navigator.confirmLeaving()) {
                request.consume();
            }
        });
    }
}

package com.twister.fx.javafx;

import javafx.application.Application;

/** Starts a {@link SpringFxApplication} from {@code main}, and no failed start stays without an explanation. */
public final class SpringFxLauncher {

    private SpringFxLauncher() {}

    /** Returns when the application has ended. After a failed start the process exits with code 1 instead. */
    public static void launch(Class<? extends SpringFxApplication> application, String... args) {
        try {
            Application.launch(application, args);
        } catch (Throwable e) {
            e.printStackTrace();
            try {
                if (!SpringFxApplication.startSettled()) {
                    new StartFailure(e, null, false).showWithoutJavaFx();
                }
            } finally {
                // Not thrown further: the launcher of a packaged application would add a message of its own.
                System.exit(1);
            }
        }
    }
}

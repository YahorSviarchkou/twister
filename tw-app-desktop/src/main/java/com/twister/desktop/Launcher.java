package com.twister.desktop;

import com.twister.fx.javafx.SpringFxLauncher;
import javafx.application.Application;

/** Must not extend {@link Application}: the JVM refuses to start such a main class from the classpath. */
// TODO(discuss): JavaFX and SQLite unpack DLLs into the profile, and System.load fails for a path outside the ANSI
// code page (a Georgian user name on Russian Windows): the app does not start. Ship the DLLs with the installer?
public final class Launcher {

    private Launcher() {}

    public static void main(String[] args) {
        SpringFxLauncher.launch(TwisterFx.class, args);
    }
}

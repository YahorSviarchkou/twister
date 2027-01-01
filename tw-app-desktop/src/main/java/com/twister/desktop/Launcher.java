package com.twister.desktop;

import com.twister.fx.javafx.SpringFxLauncher;
import javafx.application.Application;

/** Must not extend {@link Application}: the JVM refuses to start such a main class from the classpath. */
public final class Launcher {

    private Launcher() {}

    public static void main(String[] args) {
        SpringFxLauncher.launch(TwisterFx.class, args);
    }
}

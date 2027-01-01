package com.acme.consumer;

import com.twister.fx.javafx.SpringFxLauncher;

public final class Launcher {

    private Launcher() {}

    public static void main(String[] args) {
        if (!"Headless".equals(System.getProperty("glass.platform"))) {
            throw new IllegalStateException("This application is for tests and must not open real windows");
        }
        SpringFxLauncher.launch(ConsumerFx.class, args);
        System.out.println("LAUNCH RETURNED");
    }
}

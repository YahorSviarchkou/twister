package com.twister.desktop.access;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Sign-in settings of the desktop app.
 *
 * @param idleLock how long the app waits without input before it locks; zero turns the lock off
 */
@ConfigurationProperties("twister.access")
public record AccessProperties(@DefaultValue("10m") Duration idleLock) {

    public AccessProperties {
        if (idleLock.isNegative()) {
            throw new IllegalArgumentException("twister.access.idle-lock cannot be negative");
        }
    }
}

package com.twister.desktop.shell;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the main window.
 *
 * @param stateFile where the window remembers its own state on this PC, such as a collapsed side menu; without one
 *     the state lasts until the app closes
 */
@ConfigurationProperties("twister.shell")
public record ShellProperties(Path stateFile) {}

package com.twister.fx.javafx;

/**
 * Thrown while the context starts, typically by an {@code EnvironmentPostProcessor}, when the application must not
 * run at all, such as when another copy already uses its data. {@link SpringFxApplication} then shows the message in
 * an alert instead of the main window and exits normally.
 */
public class StartRefusedException extends RuntimeException {

    private final String title;

    /**
     * @param title the title of the alert, such as the application name
     * @param message a text for the user, already in their language: no context exists to translate it
     */
    public StartRefusedException(String title, String message) {
        super(message);
        this.title = title;
    }

    public String title() {
        return title;
    }
}

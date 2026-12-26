package com.twister.fx.javafx;

/**
 * Thrown while the context starts, typically by an {@code EnvironmentPostProcessor}, when the application must not
 * run at all, such as when another copy already uses its data. {@link SpringFxApplication} then shows the message in
 * an alert instead of the main window and exits normally; Boot reports it in one line, without the stack trace.
 */
public class StartRefusedException extends RuntimeException {

    private final String title;

    /**
     * @param title the title of the alert, such as the application name
     * @param message a text for the user, already in their language: no context exists to translate it; empty when the
     *     user stopped the start themselves, and nothing is shown
     */
    public StartRefusedException(String title, String message) {
        this(title, message, null);
    }

    /** @param cause the technical reason, for the log only */
    public StartRefusedException(String title, String message, Throwable cause) {
        super(message, cause);
        this.title = title;
    }

    public String title() {
        return title;
    }

    /** The refusal among {@code failure} and its causes, or {@code null}. */
    static StartRefusedException find(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof StartRefusedException refused) {
                return refused;
            }
        }
        return null;
    }
}

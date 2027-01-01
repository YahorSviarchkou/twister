package com.twister.fx.javafx;

import com.twister.fx.javafx.error.LogLocation;
import com.twister.fx.javafx.error.OpenLogButton;
import com.twister.fx.javafx.i18n.MessageBundles;
import com.twister.fx.javafx.window.WindowState;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.layout.Region;
import javax.swing.JOptionPane;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.MessageSource;
import org.springframework.core.env.Environment;
import org.springframework.core.env.StandardEnvironment;

/**
 * Tells the user that the application did not start and where the reason is written. It works with whatever came up
 * before the failure: without a context, a configuration or a log it falls back to the language of the computer and to a
 * file of its own.
 */
@Slf4j
final class StartFailure {

    static final String FILE_NAME = "start-error.log";

    private static final int DETAILS_LENGTH = 300;

    private final String title;
    private final String header;
    private final String text;
    private final String close;
    private final String openFolder;
    private final LogLocation location;

    /**
     * @param environment {@code null} if the start did not get that far
     * @param logged whether the log was open, so that the failure is in it
     */
    StartFailure(Throwable failure, Environment environment, boolean logged) {
        Environment settings = environment == null ? new StandardEnvironment() : environment;
        title = read(settings, "spring.application.name", "");
        location = location(failure, settings, logged, title);

        Binder binder = Binder.get(settings);
        // The default of JavaFxProperties, and the language of the computer if the settings were not read.
        Locale locale = locale(environment, binder);
        var bundles = MessageBundles.find(StartFailure.class.getClassLoader());
        // The configured ones may be what failed the start, so those of the class path are always among them.
        var basenames = new LinkedHashSet<String>();
        binder.bind("spring.messages.basename", Bindable.listOf(String.class)).ifBound(basenames::addAll);
        basenames.addAll(bundles.basenames());
        MessageSource messages = bundles.messageSource(basenames);
        header = messages.getMessage("javafx.start.failed", null, locale);
        String where = location.file() == null
                ? messages.getMessage("javafx.start.failed.noLog", null, locale)
                : messages.getMessage("javafx.start.failed.log", new Object[] {location.file()}, locale);
        text = where + "\n\n"
                + messages.getMessage("javafx.start.failed.details", new Object[] {details(failure)}, locale);
        close = messages.getMessage("javafx.dialog.close", null, locale);
        openFolder = messages.getMessage("javafx.log.open", null, locale);
    }

    /** On the FX thread; waits until the user closes the alert. */
    void show() {
        var alert = new Alert(Alert.AlertType.ERROR, text, new ButtonType(close, ButtonData.CANCEL_CLOSE));
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        if (location.file() != null) {
            OpenLogButton.addTo(alert.getDialogPane(), openFolder, location);
        }
        alert.showAndWait();
    }

    /** For a failure of JavaFX itself, such as a native library that cannot be loaded. */
    void showWithoutJavaFx() {
        log.error("{}: {}", header, text);
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        Object[] buttons = location.file() == null ? new Object[] {close} : new Object[] {close, openFolder};
        int pressed;
        do {
            pressed = JOptionPane.showOptionDialog(
                    null,
                    header + "\n\n" + text,
                    title,
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.ERROR_MESSAGE,
                    null,
                    buttons,
                    close);
            if (pressed == 1) {
                location.openFolder();
            }
        } while (pressed == 1);
    }

    private static Locale locale(Environment environment, Binder binder) {
        if (environment == null) {
            return Locale.getDefault();
        }
        try {
            // Not all settings of the starter: one of the others may be what failed the start.
            return binder.bind("twister.javafx.locale", Locale.class).orElse(Locale.US);
        } catch (RuntimeException e) {
            return Locale.getDefault();
        }
    }

    // A placeholder that cannot be resolved may be what failed the start.
    private static String read(Environment environment, String property, String otherwise) {
        try {
            return environment.getProperty(property, otherwise);
        } catch (RuntimeException e) {
            return otherwise;
        }
    }

    private static LogLocation location(Throwable failure, Environment environment, boolean logged, String name) {
        if (logged) {
            try {
                LogLocation configured = LogLocation.of(environment);
                if (configured.file() != null && Files.isRegularFile(configured.file())) {
                    return configured;
                }
            } catch (RuntimeException e) {
                failure.addSuppressed(e);
            }
        }
        Path own = WindowState.defaultFile(name, System.getenv("LOCALAPPDATA"), System.getProperty("user.home"))
                .resolveSibling(FILE_NAME);
        for (Path file : List.of(own, Path.of(System.getProperty("java.io.tmpdir"), FILE_NAME))) {
            try {
                Files.createDirectories(file.toAbsolutePath().getParent());
                try (var out = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))) {
                    out.println(OffsetDateTime.now());
                    failure.printStackTrace(out);
                    // The writer does not throw, and a full disk would leave the file empty.
                    if (out.checkError()) {
                        throw new IOException("Could not write " + file);
                    }
                }
                return new LogLocation(file.toAbsolutePath());
            } catch (IOException | RuntimeException e) {
                failure.addSuppressed(e);
            }
        }
        return new LogLocation(null);
    }

    /** The innermost cause in one short text, so that it can be read out on the phone. */
    private static String details(Throwable failure) {
        Throwable cause = failure;
        // Limited, as causes may form a circle.
        for (int depth = 0; cause.getCause() != null && depth < 50; depth++) {
            cause = cause.getCause();
        }
        String details = cause.toString().strip();
        return details.length() <= DETAILS_LENGTH ? details : details.substring(0, DETAILS_LENGTH) + "…";
    }
}

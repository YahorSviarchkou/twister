package com.twister.fx.javafx.splash;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URL;
import java.util.ResourceBundle;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

/** The content of the splash window: any layout with a progress indicator and a status line. */
public record SplashView(Parent root, ProgressIndicator progress, Labeled status) {

    /** The FXML namespace entry with the version of the application, empty when unknown. */
    public static final String VERSION = "applicationVersion";

    private static final String DEFAULT_STYLESHEET = "splash.css";

    /**
     * Loads the content from FXML without a controller.
     *
     * @throws IllegalStateException without {@code fx:id="progress"} ({@link ProgressIndicator}) or {@code
     *     fx:id="status"} ({@link Labeled})
     */
    public static SplashView load(URL location, ResourceBundle resources, String version) {
        var loader = new FXMLLoader(location, resources);
        loader.getNamespace().put(VERSION, version);
        Parent root;
        try {
            root = loader.load();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load the splash view " + location, e);
        }
        if (loader.getNamespace().get("progress") instanceof ProgressIndicator progress
                && loader.getNamespace().get("status") instanceof Labeled status) {
            return new SplashView(root, progress, status);
        }
        throw new IllegalStateException(
                location + " needs a ProgressIndicator with fx:id=\"progress\" and a Labeled with fx:id=\"status\"");
    }

    /** The application name over a progress bar and the status line, in the colours of the theme. */
    static SplashView standard(String applicationName) {
        var name = new Label(applicationName);
        name.getStyleClass().add("splash-name");
        var progress = new ProgressBar();
        progress.setMaxWidth(Double.MAX_VALUE);
        var status = new Label();
        status.getStyleClass().add("splash-status");
        var root = new VBox(name, progress, status);
        root.getStyleClass().add("splash");
        root.getStylesheets()
                .add(SplashView.class.getResource(DEFAULT_STYLESHEET).toExternalForm());
        return new SplashView(root, progress, status);
    }
}

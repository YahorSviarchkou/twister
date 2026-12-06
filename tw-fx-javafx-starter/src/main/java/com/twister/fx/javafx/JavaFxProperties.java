package com.twister.fx.javafx;

import com.twister.fx.javafx.theme.ThemeMode;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the starter. All of them have defaults.
 *
 * @param locale language of the texts and format of numbers and dates; {@link SpringFxApplication} makes it the JVM
 *     default too, for the built-in texts of the controls
 */
// @DefaultValue on the nested records too: without it they are null when no property is set.
@ConfigurationProperties("twister.javafx")
public record JavaFxProperties(
        @DefaultValue("en_US") Locale locale,
        @DefaultValue("light") ThemeMode theme,
        @DefaultValue Cache cache,
        @DefaultValue Tasks tasks,
        @DefaultValue Notifications notifications,
        @DefaultValue Window window,
        @DefaultValue Styles styles,
        @DefaultValue Splash splash) {

    /**
     * @param enabled switches caching of the screens marked {@code @FxView(cached = true)}
     * @param ttl how long a screen is kept unless {@code @FxView} sets its own time
     */
    public record Cache(
            @DefaultValue("false") boolean enabled,
            @DefaultValue("1h") Duration ttl) {}

    /** @param shutdownTimeout how long closing waits for running tasks before interrupting them */
    public record Tasks(@DefaultValue("5s") Duration shutdownTimeout) {}

    /** @param duration how long a notification stays visible */
    public record Notifications(@DefaultValue("4s") Duration duration) {}

    /** @param stateFile by default {@code window-state.properties} in the user's folder of the application */
    public record Window(Path stateFile) {}

    /**
     * The application's own look over the theme.
     *
     * @param stylesheets resource locations of stylesheets added to every scene after the theme, in this order
     * @param fonts resource locations or patterns of font files loaded at start, such as {@code
     *     classpath:/fonts/*.ttf}; stylesheets refer to them by family name
     */
    public record Styles(List<String> stylesheets, List<String> fonts) {

        public Styles {
            stylesheets = stylesheets == null ? List.of() : List.copyOf(stylesheets);
            fonts = fonts == null ? List.of() : List.copyOf(fonts);
        }
    }

    /**
     * The small window shown while the context starts, read before the context exists.
     *
     * @param view resource location of an FXML file for the content, such as {@code classpath:/app/Splash.fxml}:
     *     it needs a {@code ProgressIndicator} with {@code fx:id="progress"} and a {@code Labeled} with {@code
     *     fx:id="status"}, may use {@code %key} texts and {@code $applicationVersion}; by default the application
     *     name over a progress bar
     * @param recordFile keeps the number of startup steps of the last successful start, against which progress is
     *     measured; by default {@code startup.properties} in the user's folder of the application
     * @param phases message keys shown while the beans of these names are created, such as {@code
     *     [flywayInitializer]: app.splash.database}
     */
    public record Splash(
            @DefaultValue("true") boolean enabled, String view, Path recordFile, Map<String, String> phases) {

        public Splash {
            phases = phases == null ? Map.of() : Map.copyOf(phases);
        }
    }
}

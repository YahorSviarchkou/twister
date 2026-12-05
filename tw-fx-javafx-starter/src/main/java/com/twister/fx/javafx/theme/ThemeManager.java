package com.twister.fx.javafx.theme;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import atlantafx.base.theme.Theme;
import com.twister.fx.javafx.concurrent.FxThread;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.List;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Scene;
import javafx.scene.text.Font;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The light and dark AtlantaFX themes as a bean, with the application's own stylesheets and fonts over them. Delegates
 * to AtlantaFX's manager, so that its theme options keep working.
 *
 * <p>The theme is the user agent stylesheet of the whole application; the application's stylesheets are added to each
 * scene by {@link #style(Scene)}, so they win over the theme and can redefine its looked-up colours.
 */
public class ThemeManager {

    private static final Logger log = LoggerFactory.getLogger(ThemeManager.class);

    private final ReadOnlyObjectWrapper<ThemeMode> mode;
    private final List<String> stylesheets;
    private final List<URL> fonts;
    private boolean fontsLoaded;

    public ThemeManager(ThemeMode initialMode) {
        this(initialMode, List.of(), List.of());
    }

    /**
     * @param stylesheets URLs of the application's stylesheets, in the order they are added
     * @param fonts font files loaded once, before the theme is first applied
     */
    public ThemeManager(ThemeMode initialMode, List<URL> stylesheets, List<URL> fonts) {
        mode = new ReadOnlyObjectWrapper<>(this, "mode", initialMode);
        this.stylesheets = stylesheets.stream().map(URL::toExternalForm).toList();
        this.fonts = List.copyOf(fonts);
    }

    /** {@code SpringFxApplication} calls it before it publishes the stage. */
    public void apply() {
        loadFonts();
        apply(mode.get());
    }

    public void setMode(ThemeMode newMode) {
        apply(newMode);
        mode.set(newMode);
    }

    public ThemeMode getMode() {
        return mode.get();
    }

    public ReadOnlyObjectProperty<ThemeMode> modeProperty() {
        return mode.getReadOnlyProperty();
    }

    /** Adds the application's stylesheets the scene does not have yet, after its own. */
    public void style(Scene scene) {
        stylesheets.stream()
                .filter(stylesheet -> !scene.getStylesheets().contains(stylesheet))
                .forEach(scene.getStylesheets()::add);
    }

    /** The application's stylesheets as URLs, as scenes and dialog panes take them. */
    public List<String> stylesheets() {
        return stylesheets;
    }

    private void loadFonts() {
        if (fontsLoaded) {
            return;
        }
        fontsLoaded = true;
        for (URL url : fonts) {
            // A missing font only changes the look, so the application still starts.
            try (InputStream in = url.openStream()) {
                Font font = Font.loadFont(in, 0);
                if (font == null) {
                    log.warn("Not a font JavaFX can load: {}", url);
                } else {
                    log.debug("Loaded font {} of family {}", font.getName(), font.getFamily());
                }
            } catch (IOException e) {
                log.warn("Cannot read the font {}", url, e);
            }
        }
    }

    private static void apply(ThemeMode mode) {
        // AtlantaFX's manager sets a stylesheet when its class loads: off the FX thread that breaks it for good.
        FxThread.check();
        Theme theme = switch (mode) {
            case LIGHT -> new PrimerLight();
            case DARK -> new PrimerDark();
        };
        atlantafx.base.theme.ThemeManager.instance().setTheme(theme);
    }
}

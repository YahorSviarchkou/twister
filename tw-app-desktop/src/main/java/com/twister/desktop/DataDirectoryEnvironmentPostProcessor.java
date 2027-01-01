package com.twister.desktop;

import com.twister.fx.javafx.JavaFxProperties;
import com.twister.fx.javafx.StartRefusedException;
import com.twister.fx.javafx.i18n.MessageBundles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Creates {@code twister.data-dir}, locks it for this process ({@link DataFolderLock}) and replaces the property with
 * the real path of the locked folder. Not a bean: the log opens its file before any bean exists, and SQLite does not
 * create folders. A relative path, a folder that cannot be used and one that another process holds stop the start
 * with a {@link StartRefusedException} before anything in it is opened.
 */
class DataDirectoryEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String IN_USE = "startup.dataFolderInUse";
    static final String UNUSABLE = "startup.dataFolderUnusable";
    static final String NOT_ABSOLUTE = "startup.dataFolderNotAbsolute";

    private static final String PROPERTY = "twister.data-dir";
    private static final String OLD_LOGS = "logging.logback.rollingpolicy.file-name-pattern";
    private static final String RESOLVED_SOURCE = "twisterResolvedDataDir";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String configured = environment.getRequiredProperty(PROPERTY);
        Path directory = absolute(configured);
        if (directory == null) {
            throw refusal(environment, application, NOT_ABSOLUTE, configured, null);
        }
        Path canonical;
        boolean locked;
        try {
            Files.createDirectories(directory);
            canonical = directory.toRealPath();
            locked = DataFolderLock.holdForProcess(canonical);
        } catch (IOException | SecurityException e) {
            throw refusal(environment, application, UNUSABLE, directory.toString(), e);
        }
        if (!locked) {
            throw refusal(environment, application, IN_USE, canonical.toString(), null);
        }
        // The database, the log and the other files resolve ${twister.data-dir} later: give them the locked folder.
        environment
                .getPropertySources()
                .addFirst(new MapPropertySource(RESOLVED_SOURCE, Map.of(PROPERTY, canonical.toString())));
        nameOldLogs(environment);
    }

    /**
     * Logback reads {@code %} in the names of the log files of earlier days as a pattern, and there is no way to escape
     * it. A date format made of the character alone writes it.
     */
    private static void nameOldLogs(ConfigurableEnvironment environment) {
        String log = environment.getProperty("logging.file.name");
        if (log == null || !log.contains("%") || environment.containsProperty(OLD_LOGS)) {
            return;
        }
        String pattern = log.replace("%", "%d{%, aux}") + ".%d{yyyy-MM-dd}.%i.gz";
        environment.getPropertySources().addFirst(new MapPropertySource(OLD_LOGS, Map.of(OLD_LOGS, pattern)));
    }

    /** After the configuration files are read. All post-processors run before logging starts. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    /**
     * The folder, or {@code null} for a blank or relative path, including a drive-relative one such as {@code D:}:
     * they depend on the working folder, and the JDBC URL and the log would read them otherwise than this lock.
     */
    private static Path absolute(String configured) {
        if (configured.isBlank()) {
            return null;
        }
        try {
            Path path = Path.of(configured);
            return path.isAbsolute() ? path.normalize() : null;
        } catch (InvalidPathException e) {
            return null;
        }
    }

    // Texts read as the splash window reads them, as the context with the message source never starts.
    private static StartRefusedException refusal(
            ConfigurableEnvironment environment,
            SpringApplication application,
            String key,
            String folder,
            Exception cause) {
        var binder = Binder.get(environment);
        Locale locale =
                binder.bindOrCreate("twister.javafx", JavaFxProperties.class).locale();
        var bundles = MessageBundles.find(application.getClassLoader());
        List<String> basenames = binder.bind("spring.messages.basename", Bindable.listOf(String.class))
                .orElse(bundles.basenames());
        String message = bundles.messageSource(basenames).getMessage(key, new Object[] {folder}, locale);
        return new StartRefusedException(environment.getProperty("spring.application.name", ""), message, cause);
    }
}

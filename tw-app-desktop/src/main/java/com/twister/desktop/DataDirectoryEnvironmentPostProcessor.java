package com.twister.desktop;

import com.twister.fx.javafx.JavaFxProperties;
import com.twister.fx.javafx.StartRefusedException;
import com.twister.fx.javafx.i18n.MessageBundles;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Creates {@code twister.data-dir} and locks it for this process ({@link DataFolderLock}). Not a bean: the log opens
 * its file before any bean exists, and SQLite does not create folders. A folder that another process holds stops the
 * start with a {@link StartRefusedException} before anything in it is opened.
 */
class DataDirectoryEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String IN_USE = "startup.dataFolderInUse";

    private static final String PROPERTY = "twister.data-dir";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        var directory = Path.of(environment.getRequiredProperty(PROPERTY));
        boolean locked;
        try {
            Files.createDirectories(directory);
            locked = DataFolderLock.holdForProcess(directory);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot use the data folder %s (%s)".formatted(directory, PROPERTY), e);
        }
        if (!locked) {
            throw new StartRefusedException(
                    environment.getProperty("spring.application.name", ""),
                    inUseMessage(environment, application.getClassLoader(), directory.toAbsolutePath()));
        }
    }

    /** After the configuration files are read. All post-processors run before logging starts. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    // Read as the splash window reads its texts, as the context with the message source never starts.
    private static String inUseMessage(ConfigurableEnvironment environment, ClassLoader classLoader, Path folder) {
        var binder = Binder.get(environment);
        Locale locale =
                binder.bindOrCreate("twister.javafx", JavaFxProperties.class).locale();
        var bundles = MessageBundles.find(classLoader);
        List<String> basenames = binder.bind("spring.messages.basename", Bindable.listOf(String.class))
                .orElse(bundles.basenames());
        return bundles.messageSource(basenames).getMessage(IN_USE, new Object[] {folder.toString()}, locale);
    }
}

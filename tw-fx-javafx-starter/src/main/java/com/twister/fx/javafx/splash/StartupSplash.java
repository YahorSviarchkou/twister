package com.twister.fx.javafx.splash;

import com.twister.fx.javafx.JavaFxProperties;
import com.twister.fx.javafx.concurrent.FxThread;
import com.twister.fx.javafx.i18n.MessageBundles;
import com.twister.fx.javafx.i18n.MessageSourceResourceBundle;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.window.WindowState;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import javafx.application.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.event.SpringApplicationEvent;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationListener;
import org.springframework.context.MessageSource;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.metrics.ApplicationStartup;
import org.springframework.core.metrics.StartupStep;

/**
 * The splash window of {@code SpringFxApplication}, from the prepared environment until the main window is shown.
 *
 * <p>Progress counts Spring's startup steps ({@link #startup()}: Boot's phases and every bean created) against the
 * count of the last successful start, kept in {@code twister.javafx.splash.record-file}. The first start has nothing
 * to measure against and shows an indeterminate bar. The window is decoration: whatever fails here is logged and the
 * application starts without it.
 */
public final class StartupSplash implements ApplicationListener<SpringApplicationEvent>, Ordered {

    static final String STARTING = "javafx.splash.starting";
    static final String OPENING = "javafx.splash.window";

    private static final Logger log = LoggerFactory.getLogger(StartupSplash.class);
    private static final String BEAN_CREATION = "spring.beans.instantiate";
    private static final String BEAN_NAME = "beanName";
    private static final String RECORD_FILE = "startup.properties";

    private final Class<?> application;
    private final StartupProgress progress = new StartupProgress();
    private final Counter counter = new Counter();
    private volatile Map<String, String> phases = Map.of();
    private volatile String phase = STARTING;
    private volatile StartupRecord record;
    private volatile boolean closed;
    // Only on the FX thread.
    private SplashWindow window;

    /** @param application the {@code @SpringBootApplication} class, whose jar may tell the version */
    public StartupSplash(Class<?> application) {
        this.application = application;
    }

    /** Counts the steps; give it to the {@code SpringApplication} before it runs. */
    public ApplicationStartup startup() {
        return counter;
    }

    @Override
    public void onApplicationEvent(SpringApplicationEvent event) {
        switch (event) {
            case ApplicationEnvironmentPreparedEvent prepared ->
                open(prepared.getEnvironment(), prepared.getSpringApplication().getClassLoader());
            case ApplicationReadyEvent ignored -> ready();
            default -> {}
        }
    }

    /** Closes the window on the FX thread, now or later; also before it opened. */
    public void close() {
        closed = true;
        try {
            FxThread.run(this::closeWindow);
        } catch (IllegalStateException e) {
            log.debug("The FX toolkit is gone, and the splash window with it", e);
        }
    }

    /** After the post-processors and logging, which also wait for the prepared environment. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    private void open(ConfigurableEnvironment environment, ClassLoader classLoader) {
        try {
            var properties = Binder.get(environment).bindOrCreate("twister.javafx", JavaFxProperties.class);
            var settings = properties.splash();
            if (!settings.enabled()) {
                return;
            }
            String name = environment.getProperty("spring.application.name", "");
            phases = settings.phases();
            record = new StartupRecord(recordFile(settings.recordFile(), name));
            record.read().ifPresent(progress::expect);

            var resolver = new PathMatchingResourcePatternResolver(classLoader);
            var styles = properties.styles();
            var themes = new ThemeManager(
                    properties.theme(),
                    ThemeManager.locate(resolver, styles.stylesheets()),
                    ThemeManager.locate(resolver, styles.fonts()));
            Locale locale = properties.locale();
            var bundles = MessageBundles.find(classLoader);
            List<String> basenames = Binder.get(environment)
                    .bind("spring.messages.basename", Bindable.listOf(String.class))
                    .orElse(bundles.basenames());
            MessageSource messages = bundles.messageSource(basenames);
            Supplier<String> status = () -> messages.getMessage(phase, null, "", locale);
            URL view = settings.view() == null
                    ? null
                    : resolver.getResource(settings.view()).getURL();
            var resources = new MessageSourceResourceBundle(messages, locale, bundles.keys(locale, basenames));
            String version = version(classLoader);
            Supplier<SplashView> content =
                    view == null ? () -> SplashView.standard(name) : () -> SplashView.load(view, resources, version);

            // Not waiting for the window: the context starts meanwhile.
            Platform.runLater(() -> show(content, name, themes, status));
        } catch (IOException | RuntimeException e) {
            log.warn("Starting without the splash window", e);
        }
    }

    private void show(Supplier<SplashView> content, String title, ThemeManager themes, Supplier<String> status) {
        if (closed) {
            return;
        }
        try {
            window = SplashWindow.show(content.get(), title, themes, progress::fraction, status);
            log.debug(
                    "Splash window shown after {} startup steps, {}",
                    progress.steps(),
                    progress.fraction() == StartupProgress.INDETERMINATE ? "the first start" : "measured");
        } catch (RuntimeException e) {
            log.warn("Starting without the splash window", e);
        }
    }

    private void ready() {
        progress.ready();
        phase = OPENING;
        if (record != null) {
            record.write(progress.steps());
            log.debug("The context is ready after {} startup steps", progress.steps());
        }
    }

    private void closeWindow() {
        if (window != null) {
            window.close();
            window = null;
        }
    }

    private static Path recordFile(Path configured, String applicationName) {
        if (configured != null) {
            return configured;
        }
        return WindowState.defaultFile(
                        applicationName.isEmpty() ? "javafx-application" : applicationName,
                        System.getenv("LOCALAPPDATA"),
                        System.getProperty("user.home"))
                .resolveSibling(RECORD_FILE);
    }

    // Boot's build-info first, as classes run from folders have no manifest.
    private String version(ClassLoader classLoader) {
        try (InputStream in = classLoader.getResourceAsStream("META-INF/build-info.properties")) {
            if (in != null) {
                var buildInfo = new Properties();
                buildInfo.load(in);
                String version = buildInfo.getProperty("build.version");
                if (version != null) {
                    return version;
                }
            }
        } catch (IOException e) {
            log.debug("Cannot read the build info", e);
        }
        String version = application.getPackage().getImplementationVersion();
        return version == null ? "" : version;
    }

    private final class Counter implements ApplicationStartup {

        private final AtomicLong ids = new AtomicLong();

        @Override
        public StartupStep start(String name) {
            progress.step();
            return new Step(name, ids.incrementAndGet());
        }
    }

    /** Shows the phase of a bean while that bean is created, then the phase before it. */
    private final class Step implements StartupStep {

        private final String name;
        private final long id;
        private String previousPhase;

        private Step(String name, long id) {
            this.name = name;
            this.id = id;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public long getId() {
            return id;
        }

        @Override
        public Long getParentId() {
            return null;
        }

        @Override
        public StartupStep tag(String key, String value) {
            if (BEAN_CREATION.equals(name) && BEAN_NAME.equals(key) && previousPhase == null) {
                String beanPhase = phases.get(value);
                if (beanPhase != null) {
                    previousPhase = phase;
                    phase = beanPhase;
                }
            }
            return this;
        }

        @Override
        public StartupStep tag(String key, Supplier<String> value) {
            return this;
        }

        @Override
        public Tags getTags() {
            return Collections::emptyIterator;
        }

        @Override
        public void end() {
            if (previousPhase != null) {
                phase = previousPhase;
            }
        }
    }
}

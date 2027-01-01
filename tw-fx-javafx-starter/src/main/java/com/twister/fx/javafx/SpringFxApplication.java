package com.twister.fx.javafx;

import com.twister.fx.javafx.error.FxErrorHandler;
import com.twister.fx.javafx.splash.StartupSplash;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.window.WindowState;
import java.util.List;
import java.util.function.Consumer;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.boot.context.logging.LoggingApplicationListener;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Runs Spring inside the JavaFX lifecycle: the context starts in {@link #init()}, {@link StageReadyEvent} is
 * published in {@link #start(Stage)} and the context is closed in {@link #stop()}. A {@link StartupSplash} shows the
 * progress from the prepared environment until the listeners of {@link StageReadyEvent} have returned. Before it,
 * {@link DefaultLocale} makes {@code twister.javafx.locale} the JVM default, which the built-in texts of the controls
 * follow.
 *
 * <p>The class with {@code main} must not extend {@link Application}, otherwise the JVM refuses to start it from
 * the classpath. It calls {@link SpringFxLauncher#launch}. Exit with {@code Platform.exit()}.
 *
 * <p>A {@link StartRefusedException} from the start of the context is shown in an alert, after which the application
 * exits without opening its window. After any other failure the alert says where the log is.
 */
@Slf4j
public abstract class SpringFxApplication extends Application {

    // Static, as the launcher never sees the instance.
    private static volatile boolean startSettled;

    private ConfigurableApplicationContext context;
    private StartupSplash splash;
    private StartRefusedException refusal;
    private Throwable failure;
    private volatile ConfigurableEnvironment environment;
    private volatile boolean logOpen;
    private Thread.UncaughtExceptionHandler previousHandler;

    /** The {@code @SpringBootApplication} class of the assembly. */
    protected abstract Class<?> springApplication();

    /** Off the FX thread, which stays free to draw the splash window meanwhile. */
    @Override
    public final void init() {
        splash = new StartupSplash(springApplication());
        try {
            context = new SpringApplicationBuilder(springApplication())
                    .headless(false)
                    .web(WebApplicationType.NONE)
                    .applicationStartup(splash.startup())
                    .listeners(
                            // Around the one that opens the log.
                            new WhenPrepared(
                                    LoggingApplicationListener.DEFAULT_ORDER - 1, prepared -> environment = prepared),
                            new WhenPrepared(LoggingApplicationListener.DEFAULT_ORDER + 1, prepared -> logOpen = true),
                            new DefaultLocale(),
                            splash)
                    .run(getParameters().getRaw().toArray(String[]::new));
        } catch (Throwable e) {
            // Also an error, such as a native library that cannot be loaded. Shown by start(), on the FX thread.
            splash.close();
            refusal = StartRefusedException.find(e);
            failure = refusal == null ? e : null;
        }
    }

    @Override
    public final void start(Stage primaryStage) {
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        if (refusal != null) {
            showRefusal();
            startSettled = true;
            return;
        }
        if (failure != null) {
            throw explained(failure);
        }
        try {
            Thread.setDefaultUncaughtExceptionHandler(context.getBean(FxErrorHandler.class));
            context.getBean(ThemeManager.class).apply();
            context.getBean(WindowState.class).attach(primaryStage);
            context.publishEvent(new StageReadyEvent(primaryStage));
            startSettled = true;
        } catch (Throwable e) {
            log.error("The application failed to start", e);
            splash.close();
            // One message is enough, whatever else fails from here on.
            context.getBeanProvider(FxErrorHandler.class).ifAvailable(FxErrorHandler::onlyLog);
            throw explained(e);
        } finally {
            splash.close();
        }
    }

    /** The launcher calls it on the FX thread when the last window closed, also when {@link #start} failed. */
    @Override
    public final void stop() {
        try (var ignored = context) {
            // Platform.exit() leaves windows open. Hidden here, they save their state while the beans still work,
            // and modal ones leave their event loops, which the toolkit's own exit breaks with an exception.
            List.copyOf(Window.getWindows()).reversed().forEach(Window::hide);
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler);
        }
    }

    /** Whether the start succeeded or the user was told why it did not. */
    static boolean startSettled() {
        return startSettled;
    }

    /** What to throw after the user has closed the alert. */
    private IllegalStateException explained(Throwable cause) {
        new StartFailure(cause, environment, logOpen).show();
        startSettled = true;
        return new IllegalStateException("The application failed to start", cause);
    }

    private void showRefusal() {
        if (refusal.getMessage().isEmpty()) {
            Platform.exit();
            return;
        }
        var alert = new Alert(Alert.AlertType.ERROR, refusal.getMessage(), ButtonType.OK);
        alert.setTitle(refusal.title());
        alert.setHeaderText(null);
        alert.showAndWait();
        Platform.exit();
    }

    private record WhenPrepared(int order, Consumer<ConfigurableEnvironment> action)
            implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

        @Override
        public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
            action.accept(event.getEnvironment());
        }

        @Override
        public int getOrder() {
            return order;
        }
    }
}

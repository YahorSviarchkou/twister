package com.twister.fx.javafx;

import com.twister.fx.javafx.error.FxErrorHandler;
import com.twister.fx.javafx.splash.StartupSplash;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.window.WindowState;
import java.util.List;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Runs Spring inside the JavaFX lifecycle: the context starts in {@link #init()}, {@link StageReadyEvent} is
 * published in {@link #start(Stage)} and the context is closed in {@link #stop()}. A {@link StartupSplash} shows the
 * progress from the prepared environment until the listeners of {@link StageReadyEvent} have returned. Before it,
 * {@link DefaultLocale} makes {@code twister.javafx.locale} the JVM default, which the built-in texts of the controls
 * follow.
 *
 * <p>The class with {@code main} must not extend {@link Application}, otherwise the JVM refuses to start it from
 * the classpath. It calls {@code Application.launch(subclass, args)}. Exit with {@code Platform.exit()}.
 *
 * <p>A {@link StartRefusedException} from the start of the context is shown in an alert, after which the application
 * exits without opening its window.
 */
@Slf4j
public abstract class SpringFxApplication extends Application {

    private ConfigurableApplicationContext context;
    private StartupSplash splash;
    private StartRefusedException refusal;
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
                    .listeners(new DefaultLocale(), splash)
                    .run(getParameters().getRaw().toArray(String[]::new));
        } catch (RuntimeException e) {
            splash.close();
            refusal = refusal(e);
            if (refusal == null) {
                throw e;
            }
        }
    }

    @Override
    public final void start(Stage primaryStage) {
        previousHandler = Thread.getDefaultUncaughtExceptionHandler();
        if (refusal != null) {
            showRefusal();
            return;
        }
        try {
            Thread.setDefaultUncaughtExceptionHandler(context.getBean(FxErrorHandler.class));
            context.getBean(ThemeManager.class).apply();
            context.getBean(WindowState.class).attach(primaryStage);
            context.publishEvent(new StageReadyEvent(primaryStage));
        } catch (RuntimeException e) {
            // The launcher only prints it to the console, which an installed application does not have.
            log.error("The application failed to start", e);
            throw e;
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

    private void showRefusal() {
        log.info("The application refused to start: {}", refusal.getMessage());
        var alert = new Alert(Alert.AlertType.ERROR, refusal.getMessage(), ButtonType.OK);
        alert.setTitle(refusal.title());
        alert.setHeaderText(null);
        alert.showAndWait();
        Platform.exit();
    }

    private static StartRefusedException refusal(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof StartRefusedException refused) {
                return refused;
            }
        }
        return null;
    }
}

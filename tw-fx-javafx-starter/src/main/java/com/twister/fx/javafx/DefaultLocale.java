package com.twister.fx.javafx;

import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.boot.context.logging.LoggingApplicationListener;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.ApplicationListener;
import org.springframework.core.Ordered;

/**
 * Makes {@code twister.javafx.locale} the JVM default locale, as soon as the environment is prepared. JavaFX controls
 * take their built-in texts and formats from the default: the month and weekday names of a {@code DatePicker} popup,
 * its chronology, context menus and dialog buttons; on a computer in another language they would mix with the
 * application's texts otherwise.
 *
 * <p>Controls read the default when they are created; changing the language at runtime has to set the default again
 * and recreate the screens.
 */
@Slf4j
final class DefaultLocale implements ApplicationListener<ApplicationEnvironmentPreparedEvent>, Ordered {

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        Locale computer = Locale.getDefault(Locale.Category.FORMAT);
        Locale selected = Binder.get(event.getEnvironment())
                .bindOrCreate("twister.javafx", JavaFxProperties.class)
                .locale();
        Locale.setDefault(selected);
        log.info("Language of the application: {}, of the computer: {}", selected, computer);
    }

    /** After the configuration files and the logging, before the splash window creates the first control. */
    @Override
    public int getOrder() {
        return LoggingApplicationListener.DEFAULT_ORDER + 1;
    }
}

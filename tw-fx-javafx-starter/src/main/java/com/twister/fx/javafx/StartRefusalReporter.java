package com.twister.fx.javafx;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringBootExceptionReporter;

/**
 * Reports a {@link StartRefusedException} in one line instead of Boot's "Application run failed" with the stack
 * trace: the refusal is expected, and {@link SpringFxApplication} shows it to the user.
 */
@Slf4j
final class StartRefusalReporter implements SpringBootExceptionReporter {

    @Override
    public boolean reportException(Throwable failure) {
        StartRefusedException refusal = StartRefusedException.find(failure);
        if (refusal == null) {
            return false;
        }
        Throwable cause = refusal.getCause();
        if (cause == null) {
            log.warn("The application refused to start: {}", refusal.getMessage());
        } else {
            log.warn("The application refused to start: {} ({})", refusal.getMessage(), cause.toString());
        }
        return true;
    }
}

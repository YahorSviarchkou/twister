package com.twister.domain.order;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.Objects;

/**
 * The findings or the fee of a recorded diagnosis changed.
 *
 * @param previous the diagnosis as it was, with who recorded it and when
 */
public record DiagnosisReplaced(DiagnosticReport previous, UserId by, Instant at) implements OrderActivity {

    public DiagnosisReplaced {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(at, "at");
    }
}

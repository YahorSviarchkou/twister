package com.twister.domain.order;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

public record DueDateMoved(LocalDate from, LocalDate to, UserId by, Instant at) implements OrderActivity {

    public DueDateMoved {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(at, "at");
        if (from.equals(to)) {
            throw new IllegalArgumentException("A due date move must change the date");
        }
    }
}

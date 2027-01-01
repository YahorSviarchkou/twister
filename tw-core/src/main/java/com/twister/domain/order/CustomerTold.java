package com.twister.domain.order;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.Objects;

/** The customer was told that the vehicle is ready to be collected. */
public record CustomerTold(ContactChannel channel, UserId by, Instant at) implements OrderActivity {

    public CustomerTold {
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(at, "at");
    }
}

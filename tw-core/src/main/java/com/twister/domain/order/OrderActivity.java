package com.twister.domain.order;

import com.twister.domain.access.UserId;
import java.time.Instant;

/** A change of the order beyond its status. The status history keeps status changes only. */
public sealed interface OrderActivity permits DueDateMoved {

    UserId by();

    Instant at();
}

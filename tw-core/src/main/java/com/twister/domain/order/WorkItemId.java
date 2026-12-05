package com.twister.domain.order;

import java.util.Objects;
import java.util.UUID;

public record WorkItemId(UUID value) {

    public WorkItemId {
        Objects.requireNonNull(value, "value");
    }

    public static WorkItemId newId() {
        return new WorkItemId(UUID.randomUUID());
    }
}

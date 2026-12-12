package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.UUID;

public record AccessEvent(UUID id, AccessEventKind kind, UserId subject, UserId actor, Instant at) {

    AccessEvent(AccessEventKind kind, UserId subject, UserId actor, Instant at) {
        this(UUID.randomUUID(), kind, subject, actor, at);
    }
}

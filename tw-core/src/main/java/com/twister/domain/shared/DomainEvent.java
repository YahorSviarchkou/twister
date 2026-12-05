package com.twister.domain.shared;

import java.time.Instant;

/** Something that happened in an aggregate; use cases publish it after the aggregate is saved. */
public interface DomainEvent {

    Instant occurredAt();
}

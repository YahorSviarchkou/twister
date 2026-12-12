package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.Optional;

/** A person to pick at the sign-in screen. */
public record UserTile(
        UserId userId, String displayName, boolean owner, boolean hasPin, Optional<Instant> recoveredAt) {}

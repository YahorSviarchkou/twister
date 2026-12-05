package com.twister.workflow.access;

import com.twister.domain.access.UserId;

/** A person to pick at the sign-in screen. */
public record UserTile(UserId userId, String displayName) {}

package com.twister.workflow.access;

import com.twister.domain.access.UserId;

/** A person came back to the workshop and signs in with their old PIN. */
public record ReactivateUser(UserId userId) {}

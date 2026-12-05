package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;

/** The owner gives a person who forgot their PIN a new one. */
public record ResetPin(UserId userId, Pin pin) {}

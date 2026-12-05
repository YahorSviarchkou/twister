package com.twister.workflow.access;

import com.twister.domain.access.Pin;

/** The signed-in person replaces their PIN, confirming the current one. */
public record ChangeOwnPin(Pin current, Pin next) {}

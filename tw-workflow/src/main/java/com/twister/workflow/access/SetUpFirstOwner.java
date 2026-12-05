package com.twister.workflow.access;

import com.twister.domain.access.Pin;

/** The owner creates their own account on the first start, while the workshop has no accounts at all. */
public record SetUpFirstOwner(String displayName, Pin pin) {}

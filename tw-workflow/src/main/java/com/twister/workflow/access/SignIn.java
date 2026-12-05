package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;

/** A person picked their name at the sign-in screen and typed their PIN. */
public record SignIn(UserId userId, Pin pin) {}

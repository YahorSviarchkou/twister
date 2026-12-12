package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;

public record SetOwnPin(UserId userId, Pin pin) {}

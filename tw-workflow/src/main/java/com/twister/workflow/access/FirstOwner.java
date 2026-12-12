package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.RecoveryCode;

public record FirstOwner(Actor actor, RecoveryCode code) {}

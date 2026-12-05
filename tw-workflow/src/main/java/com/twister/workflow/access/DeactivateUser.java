package com.twister.workflow.access;

import com.twister.domain.access.UserId;

/** A person left the workshop: they cannot sign in any more, and histories keep their name. */
public record DeactivateUser(UserId userId) {}

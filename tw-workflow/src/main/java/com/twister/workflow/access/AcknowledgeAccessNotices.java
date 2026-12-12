package com.twister.workflow.access;

import com.twister.domain.access.UserId;

/** The owner who saw the notices up to sequence number {@code upTo}; refused unless they are still signed in. */
public record AcknowledgeAccessNotices(UserId owner, long upTo) {}

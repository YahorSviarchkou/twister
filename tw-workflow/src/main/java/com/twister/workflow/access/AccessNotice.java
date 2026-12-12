package com.twister.workflow.access;

import java.time.Instant;

/** An access event shown to another owner; {@code seq} is what they acknowledge, {@code at} what they read. */
public record AccessNotice(long seq, AccessEventKind kind, String subjectName, String actorName, Instant at) {}

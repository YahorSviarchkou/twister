package com.twister.workflow.access;

import java.time.Instant;

/**
 * An access event shown to an owner who did not cause it; {@code seq} is what they acknowledge, {@code at} what they
 * read.
 *
 * @param aboutReader whether it was done to the owner who reads it
 */
public record AccessNotice(
        long seq, AccessEventKind kind, String subjectName, String actorName, Instant at, boolean aboutReader) {}

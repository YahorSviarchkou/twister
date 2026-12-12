package com.twister.workflow.access;

import java.time.Instant;

public record AccessNotice(AccessEventKind kind, String subjectName, String actorName, Instant at) {}

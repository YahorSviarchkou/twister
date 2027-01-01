package com.twister.workflow.order;

import com.twister.domain.access.UserId;

/** What was recorded on orders under this person's name, newest first. */
public record ShowPersonActivity(UserId person) {}

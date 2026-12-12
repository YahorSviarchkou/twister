package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;

/** A new recovery code for {@code owner}; refused unless they are the one signed in when it runs. */
public record IssueRecoveryCode(UserId owner, Pin pin) {}

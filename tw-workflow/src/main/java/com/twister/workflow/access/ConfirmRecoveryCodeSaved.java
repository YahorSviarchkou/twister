package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.UserId;

/** The owner wrote down the code they were shown; refused for anyone else or a code that has been replaced. */
public record ConfirmRecoveryCodeSaved(UserId owner, RecoveryCode code) {}

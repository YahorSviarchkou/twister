package com.twister.workflow.order;

import com.twister.domain.access.UserId;
import java.time.Instant;

/**
 * One entry of a status history as the order card shows it.
 *
 * @param from {@code null} for the first entry
 * @param byName the display name of the staff member, {@code null} if the account is unknown
 * @param note free text, for example the reason of a cancellation
 */
public record StatusEntry<S>(S from, S to, UserId by, String byName, Instant at, String note) {}

package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.util.Objects;

/**
 * The customer's consent to an estimate.
 *
 * @param approvedBy who approved for the customer, as told to the staff; empty only for an automatic approval
 * @param total the estimate total that was approved
 * @param recordedBy the staff member who recorded it
 */
public record Approval(ApprovalChannel channel, String approvedBy, Money total, UserId recordedBy, Instant at) {

    public Approval {
        Objects.requireNonNull(channel, "channel");
        if (channel != ApprovalChannel.AUTOMATIC && (approvedBy == null || approvedBy.isBlank())) {
            throw new DomainException("order.approval.approvedBy");
        }
        Objects.requireNonNull(total, "total");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(at, "at");
    }

    public static Approval automatic(Money total, UserId by, Instant at) {
        return new Approval(ApprovalChannel.AUTOMATIC, null, total, by, at);
    }
}

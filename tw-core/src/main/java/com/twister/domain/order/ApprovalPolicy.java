package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * The "no call needed" threshold: estimates strictly below it are approved without asking the customer.
 *
 * @param noCallBelow zero means the customer is always asked
 */
public record ApprovalPolicy(Money noCallBelow) {

    public static final ApprovalPolicy ALWAYS_ASK = new ApprovalPolicy(Money.ZERO);

    public ApprovalPolicy {
        Objects.requireNonNull(noCallBelow, "noCallBelow");
    }

    public Optional<Approval> autoApprove(Money total, UserId by, Instant at) {
        return total.isLessThan(noCallBelow) ? Optional.of(Approval.automatic(total, by, at)) : Optional.empty();
    }
}

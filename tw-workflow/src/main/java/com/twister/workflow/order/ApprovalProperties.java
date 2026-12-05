package com.twister.workflow.order;

import com.twister.domain.order.ApprovalPolicy;
import com.twister.domain.shared.Money;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Approval rules from configuration until the workshop can change them on a settings screen.
 *
 * @param noCallBelow estimates strictly below this amount, in minor units, are approved without a call; {@code 0}
 *     means the customer is always asked
 */
@ConfigurationProperties("twister.order.approval")
public record ApprovalProperties(@DefaultValue("0") long noCallBelow) implements ApprovalSettings {

    /** Rejects a negative threshold while the properties are bound, so a wrong setting stops the start. */
    public ApprovalProperties {
        if (noCallBelow < 0) {
            throw new IllegalArgumentException(
                    "twister.order.approval.no-call-below must not be negative, was " + noCallBelow);
        }
    }

    @Override
    public ApprovalPolicy policy() {
        return new ApprovalPolicy(new Money(noCallBelow));
    }
}

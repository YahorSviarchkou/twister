package com.twister.workflow.order;

import com.twister.domain.order.ApprovalPolicy;

/** Where the workshop's estimate approval rules come from. */
public interface ApprovalSettings {

    /** The current rule for approving estimates without calling the customer. */
    ApprovalPolicy policy();
}

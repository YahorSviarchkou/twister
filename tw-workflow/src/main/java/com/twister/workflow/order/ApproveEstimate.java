package com.twister.workflow.order;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;

/**
 * Staff record that the customer approved the estimate.
 *
 * @param approvedBy who approved for the customer, as they gave their name
 */
public record ApproveEstimate(OrderId orderId, ApprovalChannel channel, String approvedBy) {}

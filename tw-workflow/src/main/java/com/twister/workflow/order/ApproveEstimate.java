package com.twister.workflow.order;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;

/**
 * Staff record that the customer approved the estimate.
 *
 * @param expectedVersion the {@link BoardRow#version()} of the card the approval dialog showed the total from; any
 *     change since then refuses it with {@code order.stale}, so the customer never approves an amount nobody saw
 * @param approvedBy who approved for the customer, as they gave their name
 */
public record ApproveEstimate(OrderId orderId, long expectedVersion, ApprovalChannel channel, String approvedBy) {}

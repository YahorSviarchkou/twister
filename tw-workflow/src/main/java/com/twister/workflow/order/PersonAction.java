package com.twister.workflow.order;

import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One thing recorded on an order under a person's name. That is who was signed in, not necessarily who did the repair.
 */
public record PersonAction(OrderId orderId, OrderNumber number, Instant at, What what) {

    public sealed interface What {}

    /**
     * @param from {@code null} when the order was accepted
     * @param note {@code null} if none was given
     */
    public record OrderMoved(OrderStatus from, OrderStatus to, String note) implements What {}

    /**
     * @param service the work item's service as it was called when the item was added, {@code null} if it is unknown
     * @param from {@code null} when the item was added
     * @param note {@code null} if none was given
     */
    public record ItemMoved(String service, WorkItemStatus from, WorkItemStatus to, String note) implements What {}

    /** A diagnosis, also one that was replaced later. */
    public record Diagnosed(String findings) implements What {}

    /** Recorded that the estimate was approved. */
    public record EstimateApproved(ApprovalChannel channel) implements What {}

    /** Recorded that extra work was approved. */
    public record ExtraWorkApproved(String service, ApprovalChannel channel) implements What {}

    public record DueDateMoved(LocalDate from, LocalDate to) implements What {}

    public record CustomerTold(ContactChannel channel) implements What {}

    /** @param note {@code null} if none was given */
    public record PaymentRecorded(PaymentKind kind, Money amount, String note) implements What {}
}

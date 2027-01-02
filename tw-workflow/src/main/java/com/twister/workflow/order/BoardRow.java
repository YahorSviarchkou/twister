package com.twister.workflow.order;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.Balance;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.SubjectId;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.time.LocalDate;

/**
 * An order on the board, flat for a list; the order card shows the same as its header.
 *
 * @param customerPatronymic {@code null} when the customer has none; the same for the phone
 * @param subjectName how the vertical names the subject, for example the vehicle's name; {@code null} from
 *     {@link OrderQueries} and for a subject the vertical does not know
 * @param estimateTotal the sum of the active work items (not proposed, declined or cancelled), without the diagnosis
 *     fee
 * @param hasWork whether there is an active work item: work for nothing has an estimate of zero too
 * @param balance the estimate total and the diagnosis fee against the payments
 * @param acceptedAt when the order was accepted
 * @param overdue whether the due date has passed and the work is not done, see {@code RepairOrder.isOverdue}
 * @param pendingProposals how many extra work items still await the customer's decision, that is, are
 *     {@link com.twister.domain.order.WorkItemStatus#PROPOSED proposed}
 * @param readySince when the order became ready, {@code null} unless it is waiting to be collected
 * @param toldAt when the customer was last told so, {@code null} if nobody has since the order last became ready, or
 *     unless it is ready
 * @param version the stored order's {@link com.twister.domain.order.RepairOrder#version() version} when it was read;
 *     commands that cannot be undone send it back, so that they apply only to the order the user saw
 */
public record BoardRow(
        OrderId id,
        OrderNumber number,
        OrderStatus status,
        CustomerId customerId,
        String customerSurname,
        String customerName,
        String customerPatronymic,
        String customerPhone,
        SubjectId subjectId,
        String subjectName,
        String complaint,
        Money estimateTotal,
        boolean hasWork,
        Balance balance,
        Instant acceptedAt,
        LocalDate dueDate,
        boolean overdue,
        int pendingProposals,
        Instant readySince,
        Instant toldAt,
        long version) {

    public BoardRow withSubjectName(String name) {
        return new BoardRow(
                id,
                number,
                status,
                customerId,
                customerSurname,
                customerName,
                customerPatronymic,
                customerPhone,
                subjectId,
                name,
                complaint,
                estimateTotal,
                hasWork,
                balance,
                acceptedAt,
                dueDate,
                overdue,
                pendingProposals,
                readySince,
                toldAt,
                version);
    }
}

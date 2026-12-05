package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.PartLine;
import com.twister.domain.shared.Money;
import java.util.List;

/**
 * The mechanic adds a job to the estimate. The UI fills the prices from the price list and staff may change them;
 * they are fixed on the item from then on.
 */
public record AddWorkItem(OrderId orderId, long serviceTypeId, Money labour, List<PartLine> parts) {

    public AddWorkItem {
        parts = List.copyOf(parts);
    }
}

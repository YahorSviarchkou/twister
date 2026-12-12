package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.shared.Money;
import java.util.List;

public record ProposeExtraWork(
        OrderId orderId, OrderStatus expectedStatus, long serviceTypeId, Money labour, List<PartLine> parts) {

    public ProposeExtraWork {
        parts = List.copyOf(parts);
    }
}

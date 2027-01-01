package com.twister.domain.order;

import com.twister.domain.shared.DomainEvent;

/** Something that happened to one repair order; listeners that only need to know which order changed use this. */
public sealed interface OrderEvent extends DomainEvent
        permits OrderAccepted,
                OrderStatusChanged,
                WorkItemStatusChanged,
                EstimateReady,
                EstimateApproved,
                ExtraWorkProposed,
                DueDateChanged,
                CustomerInformed,
                ChargesChanged,
                PaymentRecorded {

    OrderId orderId();
}

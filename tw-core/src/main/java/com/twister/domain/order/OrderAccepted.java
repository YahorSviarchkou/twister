package com.twister.domain.order;

import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.DomainEvent;
import java.time.Instant;

public record OrderAccepted(
        OrderId orderId, OrderNumber number, CustomerId customerId, SubjectId subjectId, Instant occurredAt)
        implements DomainEvent {}

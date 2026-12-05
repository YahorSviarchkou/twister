package com.twister.domain.order;

import com.twister.domain.shared.DomainEvent;
import com.twister.domain.shared.Money;
import java.time.Instant;

/**
 * The estimate waits for the customer's decision: someone has to call or message them. An estimate below the "no call
 * needed" threshold is approved at once and raises only {@link EstimateApproved}.
 */
public record EstimateReady(OrderId orderId, Money total, Instant occurredAt) implements DomainEvent {}

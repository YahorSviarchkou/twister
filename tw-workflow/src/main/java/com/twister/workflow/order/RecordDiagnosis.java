package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.shared.Money;

/** The mechanic records what is wrong and the diagnosis fee; recording again replaces the report. */
public record RecordDiagnosis(OrderId orderId, String findings, Money fee) {}

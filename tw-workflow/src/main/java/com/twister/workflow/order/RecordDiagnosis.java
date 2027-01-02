package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.shared.Money;

/**
 * The mechanic records what is wrong and the diagnosis fee; recording again replaces the report.
 *
 * @param seen the {@link OrderCard#diagnosisVersion()} the mechanic saw, zero if there was no report yet; if someone
 *     recorded one meanwhile, this one is refused with {@code order.diagnosis.changed}
 */
public record RecordDiagnosis(OrderId orderId, int seen, String findings, Money fee) {}

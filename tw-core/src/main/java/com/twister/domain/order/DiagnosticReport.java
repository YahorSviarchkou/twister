package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import java.time.Instant;
import java.util.Objects;

/**
 * What the mechanic found. Vehicle-specific measurements (for example battery health) belong to the {@code vehicle}
 * package, not here.
 *
 * @param fee the diagnosis charge, possibly zero; it is not part of the approved estimate
 */
public record DiagnosticReport(String findings, Money fee, UserId diagnosedBy, Instant at) {

    public DiagnosticReport {
        if (findings == null || findings.isBlank()) {
            throw new DomainException("order.diagnosis.empty");
        }
        Objects.requireNonNull(fee, "fee");
        Objects.requireNonNull(diagnosedBy, "diagnosedBy");
        Objects.requireNonNull(at, "at");
    }
}

package com.twister.domain.order;

import static com.twister.domain.order.TestOrders.FRONT_DESK;
import static com.twister.domain.order.TestOrders.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ValueObjectsTest {

    @Test
    void orderNumberIsPrintedWithYearAndPaddedSequence() {
        assertEquals("2026-0142", new OrderNumber(2026, 142).toString());
    }

    @Test
    void orderNumberSequenceStartsAtOne() {
        var error = assertThrows(DomainException.class, () -> new OrderNumber(2026, 0));

        assertEquals("order.number.invalid", error.messageKey());
    }

    @Test
    void partLineNeedsAPositiveQuantity() {
        var error = assertThrows(DomainException.class, () -> new PartLine(1L, 0, new Money(100)));

        assertEquals("workItem.part.quantity", error.messageKey());
        assertEquals(new Money(300), new PartLine(1L, 3, new Money(100)).total());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void diagnosisNeedsFindings(String findings) {
        var error =
                assertThrows(DomainException.class, () -> new DiagnosticReport(findings, Money.ZERO, FRONT_DESK, NOW));

        assertEquals("order.diagnosis.empty", error.messageKey());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = " ")
    void manualApprovalNamesWhoApproved(String approvedBy) {
        var error = assertThrows(
                DomainException.class,
                () -> new Approval(ApprovalChannel.PHONE, approvedBy, Money.ZERO, FRONT_DESK, NOW));

        assertEquals("order.approval.approvedBy", error.messageKey());
    }

    @Test
    void automaticApprovalNeedsNoName() {
        Approval approval = Approval.automatic(new Money(900), FRONT_DESK, NOW);

        assertEquals(ApprovalChannel.AUTOMATIC, approval.channel());
        assertNull(approval.approvedBy());
    }

    @Test
    void policyApprovesOnlyStrictlyBelowTheThreshold() {
        var policy = new ApprovalPolicy(new Money(1_000));

        assertTrue(policy.autoApprove(new Money(999), FRONT_DESK, NOW).isPresent());
        assertEquals(Optional.empty(), policy.autoApprove(new Money(1_000), FRONT_DESK, NOW));
        assertEquals(Optional.empty(), ApprovalPolicy.ALWAYS_ASK.autoApprove(Money.ZERO, FRONT_DESK, NOW));
    }

    @Test
    void workItemTotalIsLabourPlusParts() {
        RepairOrder order = TestOrders.diagnosed();

        WorkItem item = order.addWorkItem(
                1L,
                new Money(1_000),
                List.of(new PartLine(1L, 2, new Money(250)), new PartLine(2L, 1, new Money(100))),
                ApprovalPolicy.ALWAYS_ASK,
                FRONT_DESK,
                NOW);

        assertEquals(new Money(1_600), item.total());
        assertEquals(new Money(1_000), item.labour());
        assertEquals(1L, item.serviceTypeId());
        assertEquals(2, item.parts().size());
    }
}

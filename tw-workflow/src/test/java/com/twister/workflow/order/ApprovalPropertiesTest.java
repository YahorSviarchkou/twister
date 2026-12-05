package com.twister.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.shared.Money;
import org.junit.jupiter.api.Test;

class ApprovalPropertiesTest {

    @Test
    void negativeThresholdStopsTheStart() {
        assertThatThrownBy(() -> new ApprovalProperties(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("twister.order.approval.no-call-below");
    }

    @Test
    void thresholdBecomesThePolicy() {
        assertThat(new ApprovalProperties(5_000).policy().noCallBelow()).isEqualTo(new Money(5_000));
    }
}

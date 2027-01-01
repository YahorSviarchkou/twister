package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.FailingBackground;
import com.twister.domain.order.OrderId;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DueDateDialogViewModelTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void anUnexpectedFailureLetsThePersonTryAgainOrLeave() {
        var model = new DueDateDialogViewModel(workflow.changeDueDate, workflow.openOrder, new FailingBackground());
        LocalDate today = LocalDate.now(workflow.clock);
        model.prepare(OrderId.newId(), today);
        model.dueDateProperty().set(today.plusDays(1));

        model.save();

        assertThat(model.busyProperty().get()).isFalse();
        assertThat(model.savedProperty().get()).isFalse();
    }
}

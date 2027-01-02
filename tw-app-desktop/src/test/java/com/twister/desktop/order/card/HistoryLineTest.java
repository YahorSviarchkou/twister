package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.shared.Money;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.Duration;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class HistoryLineTest {

    @Test
    void dueDateMovesSortNewestFirstAndFollowStatusChangesAtTheSameTime() {
        var workflow = new TestWorkflow();
        var id = workflow.diagnosedOrder();
        workflow.addItem(id, 100);
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        LocalDate first = TestWorkflow.DUE.plusDays(2);
        LocalDate second = first.plusDays(1);
        workflow.changeDueDate.handle(new ChangeDueDate(id, TestWorkflow.DUE, first));
        workflow.clock.advance(Duration.ofMinutes(1));
        workflow.changeDueDate.handle(new ChangeDueDate(id, first, second));

        var lines = HistoryLine.of(workflow.openOrder.handle(new OpenOrder(id)));

        assertThat(lines)
                .extracting(
                        HistoryLine::toKey,
                        line -> line.dueDateMove() == null
                                ? null
                                : line.dueDateMove().to())
                .containsExactly(
                        tuple(null, second),
                        tuple("order.status.DIAGNOSIS", null),
                        tuple("order.status.ACCEPTED", null),
                        tuple("workItem.status.CREATED", null),
                        tuple(null, first));
        assertThat(lines.getLast().dueDateMove())
                .isEqualTo(new OrderCard.DueDateMove(
                        TestWorkflow.DUE,
                        first,
                        SwitchableActor.FRONT_DESK.userId(),
                        SwitchableActor.FRONT_DESK.displayName(),
                        TestWorkflow.NOW));
        assertThat(lines.getLast().ofOrder()).isTrue();
    }

    @Test
    void aChangedDiagnosisShowsWhatItWasBefore() {
        var workflow = new TestWorkflow();
        var id = workflow.diagnosedOrder();
        var before = workflow.openOrder.handle(new OpenOrder(id)).diagnosis();
        workflow.clock.advance(Duration.ofMinutes(1));
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 1, "Bent rotor", new Money(7_00)));

        var line = HistoryLine.of(workflow.openOrder.handle(new OpenOrder(id))).getFirst();

        assertThat(line.earlierDiagnosis().before()).isEqualTo(before);
        assertThat(line.note()).isEqualTo(before.findings());
        assertThat(line.ofOrder()).isTrue();
    }
}

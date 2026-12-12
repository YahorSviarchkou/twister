package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.order.OrderStatus;
import com.twister.workflow.order.ChangeDueDate;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OrderCard;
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
        workflow.changeDueDate.handle(new ChangeDueDate(id, OrderStatus.DIAGNOSIS, first));
        workflow.clock.advance(Duration.ofMinutes(1));
        workflow.changeDueDate.handle(new ChangeDueDate(id, OrderStatus.DIAGNOSIS, second));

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
}

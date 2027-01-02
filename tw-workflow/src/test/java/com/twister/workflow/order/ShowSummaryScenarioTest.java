package com.twister.workflow.order;

import static com.twister.workflow.order.support.TestWorkflow.DUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.access.Permission;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.SubjectId;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ShowSummaryScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void limitsBothListsInBoardOrderAndNamesTheirSubjectsInOneLookup() {
        LocalDate today = DUE.plusDays(1);
        waitingOrder("Green Trek", today.plusDays(2));
        OrderId dueToday = intake("Red Kugoo", today);
        intake("Silver Giant", today);
        OrderId waitingSoon = waitingOrder("White Merida", today.plusDays(1));
        OrderId overdueWaiting = waitingOrder("Blue Cube", DUE);
        workflow.clock.advance(Duration.ofDays(5));
        List<List<SubjectId>> lookups = new ArrayList<>();
        var showSummary = new ShowSummaryHandler(
                workflow.queries,
                ids -> {
                    lookups.add(List.copyOf(ids));
                    return workflow.subjects.namesOf(ids);
                },
                workflow.session,
                workflow.access,
                workflow.clock);

        Summary summary = showSummary.handle(new ShowSummary(2));

        assertThat(summary.today()).isEqualTo(today);
        assertThat(summary.counts().byStatus())
                .containsEntry(OrderStatus.ACCEPTED, 2)
                .containsEntry(OrderStatus.WAITING_FOR_PARTS, 3);
        assertThat(summary.counts().overdue()).isOne();
        assertThat(summary.counts().dueToday()).isEqualTo(2);
        assertThat(summary.due())
                .extracting(BoardRow::id, BoardRow::subjectName, BoardRow::overdue)
                .containsExactly(tuple(overdueWaiting, "Blue Cube", true), tuple(dueToday, "Red Kugoo", false));
        assertThat(summary.waiting())
                .extracting(BoardRow::id, BoardRow::subjectName)
                .containsExactly(tuple(overdueWaiting, "Blue Cube"), tuple(waitingSoon, "White Merida"));
        assertThat(lookups)
                .singleElement()
                .satisfies(ids -> assertThat(ids)
                        .containsExactlyInAnyOrder(
                                workflow.stored(overdueWaiting).subjectId(),
                                workflow.stored(dueToday).subjectId(),
                                workflow.stored(waitingSoon).subjectId()));
    }

    @Test
    void requiresOrderViewPermission() {
        var denied = new ShowSummaryHandler(
                workflow.queries, workflow.subjects, workflow.session, (actor, permission) -> false, workflow.clock);

        assertThatThrownBy(() -> denied.handle(new ShowSummary(2)))
                .isInstanceOfSatisfying(
                        AccessDeniedException.class,
                        e -> assertThat(e.permission()).isEqualTo(Permission.ORDER_VIEW));
    }

    @Test
    void listLimitMustBePositive() {
        assertThatThrownBy(() -> new ShowSummary(0)).isInstanceOf(IllegalArgumentException.class);
    }

    private OrderId intake(String subjectName, LocalDate dueDate) {
        return workflow.accept
                .handle(new AcceptOrder(
                        workflow.customers.register("Ivanova"),
                        workflow.subjects.register(subjectName),
                        "Makes a noise",
                        IntakeNotes.NONE,
                        dueDate))
                .id();
    }

    private OrderId waitingOrder(String subjectName, LocalDate dueDate) {
        OrderId id = intake(subjectName, dueDate);
        workflow.startDiagnosis.handle(new StartDiagnosis(id));
        workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 0, "Worn chain", Money.ZERO));
        WorkItemId item = workflow.addItem(id, 2_000);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Customer"));
        workflow.move(id, item, WorkItemAction.WAIT_FOR_PARTS);
        return id;
    }
}

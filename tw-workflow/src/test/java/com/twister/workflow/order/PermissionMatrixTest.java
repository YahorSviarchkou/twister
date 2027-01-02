package com.twister.workflow.order;

import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.MECHANIC;
import static com.twister.workflow.order.support.SwitchableActor.OWNER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItemAction;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.order.support.TestWorkflow;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Every order use case against every role (tw-docs/adr/0010). An allowed action goes through; a denied one leaves the
 * stored order as it was and publishes nothing. Every role may read orders.
 */
class PermissionMatrixTest {

    private static final Actor FRONT_DESK_AND_MECHANIC =
            new Actor(UserId.newId(), "Both", Set.of(Role.FRONT_DESK, Role.MECHANIC));

    /** Prepares an order as the owner and returns the action to try on it. */
    enum UseCase {
        ACCEPT(workflow -> {
            AcceptOrder intake = workflow.intake("Flat tyre");
            return new Prepared(null, () -> workflow.accept.handle(intake));
        }),
        START_DIAGNOSIS(workflow -> {
            OrderId id = workflow.newOrder();
            return new Prepared(id, () -> workflow.startDiagnosis.handle(new StartDiagnosis(id)));
        }),
        RECORD_DIAGNOSIS(workflow -> {
            OrderId id = workflow.newOrder();
            workflow.startDiagnosis.handle(new StartDiagnosis(id));
            return new Prepared(
                    id, () -> workflow.recordDiagnosis.handle(new RecordDiagnosis(id, 0, "Bent rim", new Money(500))));
        }),
        ADD_WORK_ITEM(workflow -> {
            OrderId id = workflow.diagnosedOrder();
            return new Prepared(id, () -> workflow.addItem(id, 1_000));
        }),
        PROPOSE_EXTRA_WORK(workflow -> {
            OrderId id = approved(workflow);
            return new Prepared(id, () -> workflow.proposeExtraWork(id, 600));
        }),
        SUBMIT_ESTIMATE(workflow -> {
            OrderId id = workflow.diagnosedOrder();
            workflow.addItem(id, 1_000);
            return new Prepared(id, () -> workflow.submitEstimate.handle(new SubmitEstimate(id)));
        }),
        CLOSE_WITHOUT_REPAIR(workflow -> {
            OrderId id = workflow.diagnosedOrder();
            return new Prepared(id, () -> workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id)));
        }),
        APPROVE_ESTIMATE(workflow -> {
            OrderId id = estimated(workflow);
            return new Prepared(
                    id,
                    () -> workflow.approveEstimate.handle(
                            new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Customer")));
        }),
        DECLINE_ESTIMATE(workflow -> {
            OrderId id = estimated(workflow);
            return new Prepared(
                    id,
                    () -> workflow.declineEstimate.handle(
                            new DeclineEstimate(id, workflow.stored(id).version(), "Too expensive")));
        }),
        RETURN_TO_DIAGNOSIS(workflow -> {
            OrderId id = estimated(workflow);
            return new Prepared(
                    id,
                    () -> workflow.returnToDiagnosis.handle(
                            new ReturnToDiagnosis(id, workflow.stored(id).version(), "Wrong price")));
        }),
        APPROVE_EXTRA_WORK(workflow -> {
            OrderId id = approved(workflow);
            WorkItemId item = workflow.proposeExtraWork(id, 600);
            return new Prepared(
                    id,
                    () -> workflow.approveExtraWork.handle(
                            new ApproveExtraWork(id, item, ApprovalChannel.PHONE, "Customer")));
        }),
        DECLINE_EXTRA_WORK(workflow -> {
            OrderId id = approved(workflow);
            WorkItemId item = workflow.proposeExtraWork(id, 600);
            return new Prepared(id, () -> workflow.declineExtraWork.handle(new DeclineExtraWork(id, item, "Declined")));
        }),
        CANCEL(workflow -> {
            OrderId id = workflow.newOrder();
            return new Prepared(id, () -> workflow.cancel(id, "Customer changed their mind"));
        }),
        CHANGE_WORK_ITEM(workflow -> {
            OrderId id = estimated(workflow);
            workflow.approveEstimate.handle(
                    new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Customer"));
            WorkItemId item = workflow.stored(id).items().getFirst().id();
            return new Prepared(id, () -> workflow.move(id, item, WorkItemAction.START));
        }),
        REOPEN_WORK_ITEM(workflow -> {
            OrderId id = approved(workflow);
            WorkItemId item = workflow.stored(id).items().getFirst().id();
            workflow.move(id, item, WorkItemAction.START);
            workflow.move(id, item, WorkItemAction.FINISH);
            return new Prepared(
                    id,
                    () -> workflow.reopenWorkItem.handle(
                            new ReopenWorkItem(id, item, workflow.stored(id).version(), "Still squeaks")));
        }),
        CHANGE_DUE_DATE(workflow -> {
            OrderId id = workflow.newOrder();
            return new Prepared(
                    id,
                    () -> workflow.changeDueDate.handle(
                            new ChangeDueDate(id, TestWorkflow.DUE, TestWorkflow.DUE.plusDays(3))));
        }),
        HAND_OVER(workflow -> {
            OrderId id = estimated(workflow);
            workflow.approveEstimate.handle(
                    new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Customer"));
            WorkItemId item = workflow.stored(id).items().getFirst().id();
            workflow.move(id, item, WorkItemAction.START);
            workflow.move(id, item, WorkItemAction.FINISH);
            return new Prepared(id, () -> workflow.handOver(id));
        }),
        RECORD_PAYMENT(workflow -> {
            OrderId id = workflow.newOrder();
            return new Prepared(id, () -> workflow.pay(id, 1_000));
        });

        private final Function<TestWorkflow, Prepared> prepare;

        UseCase(Function<TestWorkflow, Prepared> prepare) {
            this.prepare = prepare;
        }

        private static OrderId estimated(TestWorkflow workflow) {
            OrderId id = workflow.diagnosedOrder();
            workflow.addItem(id, 1_000);
            workflow.submitEstimate.handle(new SubmitEstimate(id));
            return id;
        }

        private static OrderId approved(TestWorkflow workflow) {
            OrderId id = estimated(workflow);
            workflow.approveEstimate.handle(
                    new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Customer"));
            return id;
        }
    }

    record Prepared(OrderId order, Runnable action) {}

    static Stream<Arguments> matrix() {
        List<Arguments> rows = new ArrayList<>();
        for (UseCase useCase : UseCase.values()) {
            boolean frontDesk = switch (useCase) {
                case ACCEPT,
                        CHANGE_DUE_DATE,
                        APPROVE_ESTIMATE,
                        DECLINE_ESTIMATE,
                        APPROVE_EXTRA_WORK,
                        DECLINE_EXTRA_WORK,
                        CANCEL,
                        HAND_OVER,
                        RECORD_PAYMENT,
                        RETURN_TO_DIAGNOSIS -> true;
                default -> false;
            };
            boolean mechanic = !frontDesk || useCase == UseCase.RETURN_TO_DIAGNOSIS;
            rows.add(Arguments.of(useCase, "owner", OWNER, true));
            rows.add(Arguments.of(useCase, "front desk", FRONT_DESK, frontDesk));
            rows.add(Arguments.of(useCase, "mechanic", MECHANIC, mechanic));
            // Two roles give the union of their permissions.
            rows.add(Arguments.of(useCase, "front desk and mechanic", FRONT_DESK_AND_MECHANIC, true));
        }
        return rows.stream();
    }

    @ParameterizedTest(name = "{0} by {1}: allowed {3}")
    @MethodSource("matrix")
    void actionIsAllowedOnlyForItsRoles(UseCase useCase, String who, Actor actor, boolean allowed) {
        var workflow = new TestWorkflow();
        Prepared prepared = useCase.prepare.apply(workflow);
        RepairOrder.Snapshot before = prepared.order() == null ? null : snapshot(workflow, prepared.order());
        int published = workflow.events.published().size();

        workflow.session.switchTo(actor);

        if (allowed) {
            assertThatCode(prepared.action()::run).doesNotThrowAnyException();
            if (before == null) {
                assertThat(workflow.events.published()).hasSizeGreaterThan(published);
            } else {
                assertThat(snapshot(workflow, prepared.order()).version()).isGreaterThan(before.version());
            }
        } else {
            assertThatThrownBy(prepared.action()::run).isInstanceOf(AccessDeniedException.class);
            assertThat(workflow.events.published()).hasSize(published);
            if (before != null) {
                assertThat(snapshot(workflow, prepared.order())).isEqualTo(before);
            }
        }
    }

    static Stream<Arguments> everyRole() {
        return Stream.of(
                Arguments.of("owner", OWNER),
                Arguments.of("front desk", FRONT_DESK),
                Arguments.of("mechanic", MECHANIC));
    }

    @ParameterizedTest(name = "{0} sees the board and summary and opens an order")
    @MethodSource("everyRole")
    void everyRoleMayReadOrders(String who, Actor actor) {
        var workflow = new TestWorkflow();
        OrderId id = workflow.newOrder();

        workflow.session.switchTo(actor);

        assertThat(workflow.showBoard
                        .handle(new ShowBoard(Set.of(), null, 10, 0))
                        .rows())
                .extracting(BoardRow::id)
                .containsExactly(id);
        assertThat(workflow.showSummary.handle(new ShowSummary(10)).counts().byStatus())
                .containsEntry(OrderStatus.ACCEPTED, 1);
        assertThat(workflow.openOrder.handle(new OpenOrder(id)).order().id()).isEqualTo(id);
    }

    private static RepairOrder.Snapshot snapshot(TestWorkflow workflow, OrderId id) {
        return workflow.stored(id).snapshot();
    }
}

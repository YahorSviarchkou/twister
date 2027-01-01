package com.twister.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.domain.order.Balance;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.PaymentRecorded;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A deposit at the intake, a part at the handover, and the rest some days later. */
class PaymentsScenarioTest {

    private final TestWorkflow workflow = new TestWorkflow();

    @Test
    void theWorkshopSeesWhatWasPaidHowAndWhatIsStillDue() {
        OrderId id = workflow.diagnosedOrder();
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);
        workflow.pay(id, 200);
        workflow.session.switchTo(SwitchableActor.OWNER);
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));
        workflow.session.switchTo(SwitchableActor.FRONT_DESK);

        workflow.handOver.handle(new HandOverOrder(
                id,
                workflow.stored(id).version(),
                new PaymentEntry(PaymentKind.PAYMENT, new Money(100), PaymentMethod.CARD, "0042", null),
                "Pays the rest on Friday"));

        assertThat(owed()).extracting(BoardRow::id).containsExactly(id);
        OrderCard card = workflow.openOrder.handle(new OpenOrder(id));
        assertThat(card.order().balance()).isEqualTo(new Balance(new Money(500), new Money(300)));
        assertThat(card.history().getLast().note()).isEqualTo("Pays the rest on Friday");
        assertThat(card.payments())
                .extracting(OrderCard.PaymentLine::method, OrderCard.PaymentLine::receiptNumber)
                .containsExactly(tuple(PaymentMethod.CASH, null), tuple(PaymentMethod.CARD, "0042"));
        assertThat(card.payments())
                .extracting(OrderCard.PaymentLine::by)
                .containsOnly(SwitchableActor.FRONT_DESK.userId());

        workflow.pay(id, 200);

        assertThat(owed()).isEmpty();
        assertThat(workflow.events.published()).last().isInstanceOf(PaymentRecorded.class);
    }

    @Test
    void aDebtWithoutAReasonKeepsTheVehicleAndThePayment() {
        OrderId id = workflow.diagnosedOrder();
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));
        var payment = new PaymentEntry(PaymentKind.PAYMENT, new Money(100), PaymentMethod.CASH, null, null);

        assertThatThrownBy(() -> workflow.handOver.handle(
                        new HandOverOrder(id, workflow.stored(id).version(), payment, " ")))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).messageKey())
                .isEqualTo("order.handOver.debtReason");

        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.READY);
        assertThat(workflow.stored(id).payments()).isEmpty();
    }

    private List<BoardRow> owed() {
        return workflow.showBoard
                .handle(new ShowBoard(null, null, 10, 0, null, true))
                .rows();
    }
}

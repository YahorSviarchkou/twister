package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.Payment;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.support.TestWorkflow;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class PaymentDialogViewModelTest {

    private final TestWorkflow workflow = new TestWorkflow();
    // A ready order that costs the diagnosis fee of 5.00.
    private final OrderId id = workflow.diagnosedOrder();
    private final AtomicInteger saves = new AtomicInteger();
    private final AtomicInteger refreshes = new AtomicInteger();

    PaymentDialogViewModelTest() {
        workflow.closeWithoutRepair.handle(new CloseWithoutRepair(id));
    }

    @Test
    void aPaymentOffersWhatIsDue() {
        workflow.pay(id, 200);
        var dialog = dialog(PaymentDialogViewModel.Mode.PAYMENT);
        assertThat(dialog.amountProperty().get()).isEqualTo("3.00");
        dialog.methodProperty().set(PaymentMethod.CARD);
        dialog.receiptNumberProperty().set("0042");

        dialog.save();

        assertThat(dialog.savedProperty().get()).isTrue();
        assertThat(saves).hasValue(1);
        assertThat(workflow.stored(id).payments())
                .extracting(Payment::kind, Payment::amount, Payment::method, Payment::receiptNumber)
                .containsExactly(
                        tuple(PaymentKind.PAYMENT, new Money(200), PaymentMethod.CASH, null),
                        tuple(PaymentKind.PAYMENT, new Money(300), PaymentMethod.CARD, "0042"));
    }

    @Test
    void savingAgainStoresNothingMore() {
        var dialog = dialog(PaymentDialogViewModel.Mode.PAYMENT);
        dialog.methodProperty().set(PaymentMethod.CASH);

        dialog.save();
        dialog.save();

        assertThat(workflow.stored(id).payments()).hasSize(1);
    }

    @Test
    void anAmountThatCannotBeReadOrIsMissingIsNotStored() {
        var dialog = dialog(PaymentDialogViewModel.Mode.PAYMENT);
        dialog.methodProperty().set(PaymentMethod.CASH);
        dialog.amountProperty().set("five");

        dialog.save();

        assertThat(dialog.errorKeyProperty().get()).isEqualTo("money.invalid");
        assertThat(dialog.afterProperty().get()).isNull();

        dialog.amountProperty().set(" ");
        dialog.save();

        assertThat(dialog.errorKeyProperty().get()).isEqualTo("payment.amount.missing");
        assertThat(workflow.stored(id).payments()).isEmpty();
    }

    @Test
    void aPaymentNeedsItsMethod() {
        var dialog = dialog(PaymentDialogViewModel.Mode.PAYMENT);

        dialog.save();

        assertThat(dialog.errorKeyProperty().get()).isEqualTo("payment.method.missing");
        assertThat(dialog.savedProperty().get()).isFalse();
        assertThat(dialog.busyProperty().get()).isFalse();
    }

    @Test
    void aCorrectionStartsEmptyAndNeedsAReason() {
        workflow.pay(id, 500);
        var dialog = dialog(PaymentDialogViewModel.Mode.CORRECTION);
        assertThat(dialog.amountProperty().get()).isEmpty();
        dialog.amountProperty().set("5");
        dialog.methodProperty().set(PaymentMethod.CASH);

        dialog.save();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("payment.note.missing");

        dialog.noteProperty().set("Wrong order");
        dialog.save();

        assertThat(workflow.stored(id).balance().paid()).isEqualTo(Money.ZERO);
    }

    @Test
    void aFullPaymentAtTheHandoverNeedsNoReason() {
        var dialog = dialog(PaymentDialogViewModel.Mode.HAND_OVER);
        dialog.methodProperty().set(PaymentMethod.TRANSFER);
        assertThat(dialog.debtProperty().get()).isFalse();

        dialog.save();

        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.HANDED_OVER);
        assertThat(workflow.stored(id).balance().isOwed()).isFalse();
        assertThat(workflow.stored(id).history().getLast().note()).isNull();
    }

    @Test
    void aDebtAtTheHandoverAsksForAReason() {
        var dialog = dialog(PaymentDialogViewModel.Mode.HAND_OVER);
        dialog.amountProperty().set("");
        assertThat(dialog.debtProperty().get()).isTrue();
        assertThat(dialog.afterProperty().get().due()).isEqualTo(new Money(500));

        dialog.save();
        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.handOver.debtReason");
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.READY);

        dialog.noteProperty().set("Pays on Friday");
        dialog.save();

        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.HANDED_OVER);
        assertThat(workflow.stored(id).payments()).isEmpty();
        assertThat(workflow.stored(id).history().getLast().note()).isEqualTo("Pays on Friday");
    }

    @Test
    void aBalanceChangedMeanwhileIsShownBeforeTheNextTry() {
        var dialog = dialog(PaymentDialogViewModel.Mode.HAND_OVER);
        dialog.methodProperty().set(PaymentMethod.CASH);
        workflow.pay(id, 200);

        dialog.save();

        assertThat(dialog.errorKeyProperty().get()).isEqualTo("order.stale");
        assertThat(dialog.cardProperty().get().order().balance().paid()).isEqualTo(new Money(200));
        // The customer may have paid it all by now: the amount stays and the window says that it is too much.
        assertThat(dialog.amountProperty().get()).isEqualTo("5.00");
        assertThat(dialog.afterProperty().get().overpaid()).isEqualTo(new Money(200));
        assertThat(refreshes).hasValue(1);
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.READY);

        dialog.amountProperty().set("3.00");
        dialog.save();

        assertThat(workflow.stored(id).balance().paid()).isEqualTo(new Money(500));
        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.HANDED_OVER);
    }

    @Test
    void aHandoverPaidMeanwhileTakesNothingMore() {
        var dialog = dialog(PaymentDialogViewModel.Mode.HAND_OVER);
        dialog.methodProperty().set(PaymentMethod.CASH);
        dialog.amountProperty().set("2.00");
        dialog.noteProperty().set("Pays on Friday");
        workflow.pay(id, 500);

        dialog.save();

        assertThat(dialog.payableProperty().get()).isFalse();
        assertThat(dialog.debtProperty().get()).isFalse();

        dialog.save();

        assertThat(workflow.stored(id).status()).isEqualTo(OrderStatus.HANDED_OVER);
        assertThat(workflow.stored(id).payments()).hasSize(1);
        assertThat(workflow.stored(id).history().getLast().note()).isNull();
    }

    @Test
    void aTypedAmountStaysWhenTheBalanceChanges() {
        var dialog = dialog(PaymentDialogViewModel.Mode.PAYMENT);
        dialog.methodProperty().set(PaymentMethod.CASH);
        dialog.amountProperty().set("1.50");
        workflow.pay(id, 200);

        dialog.save();

        assertThat(dialog.amountProperty().get()).isEqualTo("1.50");
    }

    @Test
    void theCardNamesWhereThePaymentsStand() {
        assertThat(line().key()).isEqualTo("orderCard.balance.due");
        workflow.pay(id, 500);
        assertThat(line()).isEqualTo(new OrderCardViewModel.BalanceLine("orderCard.balance.paid", new Money(500)));
        workflow.pay(id, 100);
        assertThat(line()).isEqualTo(new OrderCardViewModel.BalanceLine("orderCard.balance.overpaid", new Money(100)));

        OrderId accepted = workflow.newOrder();
        workflow.pay(accepted, 300);
        assertThat(OrderCardViewModel.balanceLine(card(accepted).order()))
                .isEqualTo(new OrderCardViewModel.BalanceLine("orderCard.balance.prepaid", new Money(300)));
    }

    private OrderCardViewModel.BalanceLine line() {
        return OrderCardViewModel.balanceLine(card(id).order());
    }

    private OrderCard card(OrderId order) {
        return workflow.openOrder.handle(new OpenOrder(order));
    }

    private PaymentDialogViewModel dialog(PaymentDialogViewModel.Mode mode) {
        var dialog = new PaymentDialogViewModel(
                workflow.recordPayment,
                workflow.handOver,
                workflow.openOrder,
                new DirectBackground(),
                new FxMessages(new StaticMessageSource(), Locale.ENGLISH));
        dialog.savedProperty().addListener(saved -> saves.incrementAndGet());
        dialog.whenChangedMeanwhile(refreshes::incrementAndGet);
        dialog.prepare(mode, card(id));
        return dialog;
    }
}

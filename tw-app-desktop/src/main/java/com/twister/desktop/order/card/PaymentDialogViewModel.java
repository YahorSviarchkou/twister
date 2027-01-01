package com.twister.desktop.order.card;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.order.Balance;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.HandOverOrder;
import com.twister.workflow.order.HandOverOrderHandler;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OpenOrderHandler;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.PaymentEntry;
import com.twister.workflow.order.RecordPayment;
import com.twister.workflow.order.RecordPaymentHandler;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.ObjectBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Takes money for an order: a payment, a correction of what was recorded, or the payment at the handover. Every way
 * names the version of the order whose balance is in sight; if the order changed meanwhile, the window keeps the
 * input and shows the stored balance for another confirmation, so one payment is not entered twice.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class PaymentDialogViewModel {

    /** What the window does. */
    public enum Mode {
        PAYMENT,
        CORRECTION,
        /** Returns the vehicle; the payment is left out if the amount is blank or zero. */
        HAND_OVER
    }

    private final RecordPaymentHandler record;
    private final HandOverOrderHandler handOver;
    private final OpenOrderHandler open;
    private final Background background;
    private final Locale locale;

    private final ReadOnlyObjectWrapper<Mode> mode = new ReadOnlyObjectWrapper<>(Mode.PAYMENT);
    private final ReadOnlyObjectWrapper<OrderCard> card = new ReadOnlyObjectWrapper<>();
    private final StringProperty amount = new SimpleStringProperty("");
    private final ObjectProperty<PaymentMethod> method = new SimpleObjectProperty<>();
    private final StringProperty receiptNumber = new SimpleStringProperty("");
    private final StringProperty note = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    // Nothing is due at the handover: there is nothing to pay and nothing to explain.
    private final BooleanBinding payable = Bindings.createBooleanBinding(
            () -> mode.get() != Mode.HAND_OVER
                    || card.get() != null && card.get().order().balance().isOwed(),
            mode,
            card);
    private final ObjectBinding<Balance> after = Bindings.createObjectBinding(this::balanceAfter, card, mode, amount);
    private final BooleanBinding debt = Bindings.createBooleanBinding(
            () -> mode.get() == Mode.HAND_OVER
                    && after.get() != null
                    && after.get().isOwed(),
            mode,
            after);
    private Runnable onSaved = () -> {};
    private Runnable onChangedMeanwhile = () -> {};

    public PaymentDialogViewModel(
            RecordPaymentHandler record,
            HandOverOrderHandler handOver,
            OpenOrderHandler open,
            Background background,
            FxMessages messages) {
        this.record = record;
        this.handOver = handOver;
        this.open = open;
        this.background = background;
        this.locale = messages.locale();
    }

    /** Starts from the balance on the card; a payment offers what is due. */
    public void prepare(Mode mode, OrderCard card) {
        this.mode.set(mode);
        this.card.set(card);
        amount.set(offered(card));
    }

    /** Stores once: while the use case runs, and after it succeeded, saving again does nothing. */
    public void save() {
        if (busy.get() || saved.get()) {
            return;
        }
        Optional<Money> typed = typedAmount();
        if (typed.isEmpty()) {
            errorKey.set("money.invalid");
            return;
        }
        Runnable command = command(card.get().order().id(), typed.get());
        OrderId id = card.get().order().id();
        busy.set(true);
        background.run(
                () -> {
                    command.run();
                    return null;
                },
                done -> {
                    busy.set(false);
                    errorKey.set(null);
                    saved.set(true);
                    onSaved.run();
                },
                refused -> {
                    errorKey.set(refused.messageKey());
                    if ("order.stale".equals(refused.messageKey())) {
                        showStoredBalance(id);
                    } else {
                        busy.set(false);
                    }
                },
                () -> busy.set(false));
    }

    // Takes the input now, so that nothing typed while the use case runs gets into it.
    private Runnable command(OrderId id, Money paid) {
        long version = card.get().order().version();
        String text = note.get();
        if (mode.get() == Mode.HAND_OVER) {
            PaymentEntry payment = paid.equals(Money.ZERO) ? null : entry(PaymentKind.PAYMENT, paid, null);
            var command = new HandOverOrder(id, version, payment, debt.get() ? text : null);
            return () -> handOver.handle(command);
        }
        PaymentKind kind = mode.get() == Mode.CORRECTION ? PaymentKind.CORRECTION : PaymentKind.PAYMENT;
        var command = new RecordPayment(id, version, entry(kind, paid, text));
        return () -> record.handle(command);
    }

    private PaymentEntry entry(PaymentKind kind, Money paid, String text) {
        return new PaymentEntry(kind, paid, method.get(), receiptNumber.get(), text);
    }

    /**
     * Reads the order once, so that the next confirmation is about the balance in sight. The amount stays as it was
     * confirmed, because the money may be in the till and on a receipt by now; {@link #afterProperty()} says if it is
     * more than what is due. If the read fails, the old version stays and the next try is refused as stale again.
     */
    private void showStoredBalance(OrderId id) {
        background.run(
                () -> open.handle(new OpenOrder(id)),
                stored -> {
                    card.set(stored);
                    busy.set(false);
                    onChangedMeanwhile.run();
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                },
                () -> busy.set(false));
    }

    private String offered(OrderCard shown) {
        Money due = shown.order().balance().due();
        return mode.get() == Mode.CORRECTION || due.equals(Money.ZERO) ? "" : MoneyFormat.format(due, locale);
    }

    private Optional<Money> typedAmount() {
        if (!payable.get()) {
            return Optional.of(Money.ZERO);
        }
        String typed = amount.get();
        return typed == null || typed.isBlank() ? Optional.of(Money.ZERO) : MoneyFormat.parse(typed, locale);
    }

    private Balance balanceAfter() {
        if (card.get() == null || mode.get() == Mode.CORRECTION) {
            return null;
        }
        Balance now = card.get().order().balance();
        return typedAmount()
                .map(paid -> new Balance(now.charged(), now.paid().plus(paid)))
                .orElse(null);
    }

    /** Called when the save was refused because the order changed meanwhile, so that the card shows it too. */
    public void whenChangedMeanwhile(Runnable action) {
        onChangedMeanwhile = Objects.requireNonNull(action, "action");
    }

    /** Called once the change is stored, even if the window was closed meanwhile. */
    public void whenSaved(Runnable action) {
        onSaved = Objects.requireNonNull(action, "action");
    }

    public ReadOnlyObjectProperty<Mode> modeProperty() {
        return mode.getReadOnlyProperty();
    }

    /** The order whose balance is in sight. */
    public ReadOnlyObjectProperty<OrderCard> cardProperty() {
        return card.getReadOnlyProperty();
    }

    /** The amount as typed. */
    public StringProperty amountProperty() {
        return amount;
    }

    public ObjectProperty<PaymentMethod> methodProperty() {
        return method;
    }

    public StringProperty receiptNumberProperty() {
        return receiptNumber;
    }

    /** The reason of a correction or of a debt at the handover, or a free note on a payment. */
    public StringProperty noteProperty() {
        return note;
    }

    /** The balance with the typed amount; {@code null} for a correction and while the amount cannot be read. */
    public ObjectBinding<Balance> afterProperty() {
        return after;
    }

    /** Whether money can be taken here; what was typed before is left out once a handover has nothing due. */
    public BooleanBinding payableProperty() {
        return payable;
    }

    /** Whether the vehicle would go with a debt, which needs a reason. */
    public BooleanBinding debtProperty() {
        return debt;
    }

    /** Whether the change is being stored now; the window keeps open and its buttons wait. */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Becomes true once the change is stored; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

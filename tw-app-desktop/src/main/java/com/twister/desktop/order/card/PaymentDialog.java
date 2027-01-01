package com.twister.desktop.order.card;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.order.Balance;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** The window to take a payment, correct one, or hand the vehicle over; see {@link PaymentDialogViewModel}. */
@FxView
public class PaymentDialog {

    private final PaymentDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label customer;

    @FXML
    private Label vehicle;

    @FXML
    private Label balanceLabel;

    @FXML
    private Label balance;

    @FXML
    private Label breakdown;

    @FXML
    private VBox payment;

    @FXML
    private TextField amount;

    @FXML
    private FlowPane methods;

    @FXML
    private TextField receiptNumber;

    @FXML
    private Label after;

    @FXML
    private VBox noteBox;

    @FXML
    private Label noteLabel;

    @FXML
    private TextArea note;

    @FXML
    private Label error;

    @FXML
    private Button saveButton;

    @FXML
    private Button cancelButton;

    public PaymentDialog(PaymentDialogViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        model.cardProperty().addListener((observable, before, card) -> show(card));
        amount.textProperty().bindBidirectional(model.amountProperty());
        receiptNumber.textProperty().bindBidirectional(model.receiptNumberProperty());
        note.textProperty().bindBidirectional(model.noteProperty());
        bindMethods();

        var mode = model.modeProperty();
        // Nothing is due at the handover: there is nothing to pay and nothing to explain.
        showWhen(
                payment,
                Bindings.createBooleanBinding(
                        () -> mode.get() != PaymentDialogViewModel.Mode.HAND_OVER
                                || model.cardProperty().get() != null
                                        && model.cardProperty()
                                                .get()
                                                .order()
                                                .balance()
                                                .isOwed(),
                        mode,
                        model.cardProperty()));
        showWhen(
                noteBox,
                mode.isNotEqualTo(PaymentDialogViewModel.Mode.HAND_OVER).or(model.debtProperty()));
        noteLabel.textProperty().bind(mode.map(shown -> messages.get("paymentDialog.note." + shown.name())));
        saveButton.textProperty().bind(mode.map(shown -> messages.get("paymentDialog.save." + shown.name())));
        after.textProperty()
                .bind(Bindings.createStringBinding(
                        () -> afterText(model.afterProperty().get()), model.afterProperty()));
        showWhen(after, after.textProperty().isNotEmpty());

        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        // One click stores once: the buttons and the window wait while the use case runs.
        saveButton.disableProperty().bind(model.busyProperty());
        cancelButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
    }

    private void show(OrderCard card) {
        BoardRow order = card.order();
        customer.setText(
                order.customerPhone() == null
                        ? messages.get(
                                "paymentDialog.order",
                                order.number().toString(),
                                OrderCardViewModel.customerName(order))
                        : messages.get(
                                "paymentDialog.orderWithPhone",
                                order.number().toString(),
                                OrderCardViewModel.customerName(order),
                                order.customerPhone()));
        vehicle.setText(order.subjectName() == null ? messages.get("orderCard.unknown") : order.subjectName());
        OrderCardViewModel.BalanceLine line = OrderCardViewModel.balanceLine(order);
        balanceLabel.setText(messages.get(line.key()));
        balance.setText(money(line.amount()));
        breakdown.setText(messages.get(
                "paymentDialog.breakdown",
                money(order.estimateTotal()),
                money(card.diagnosis() == null ? Money.ZERO : card.diagnosis().fee()),
                money(order.balance().paid())));
    }

    private String afterText(Balance balance) {
        if (balance == null) {
            return "";
        }
        if (balance.isOwed()) {
            return messages.get("paymentDialog.after.due", money(balance.due()));
        }
        return balance.overpaid().equals(Money.ZERO)
                ? ""
                : messages.get("paymentDialog.after.overpaid", money(balance.overpaid()));
    }

    private void bindMethods() {
        var group = new ToggleGroup();
        for (PaymentMethod method : PaymentMethod.values()) {
            var button = new ToggleButton(messages.get("payment.method." + method.name()));
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.setUserData(method);
            button.setToggleGroup(group);
            methods.getChildren().add(button);
        }
        group.selectedToggleProperty()
                .addListener((observable, before, selected) ->
                        model.methodProperty().set(selected == null ? null : (PaymentMethod) selected.getUserData()));
    }

    public void prepare(PaymentDialogViewModel.Mode mode, OrderCard card) {
        model.prepare(mode, card);
    }

    /** The window stays open with the input and the stored balance; the action refreshes the order card. */
    public void whenChangedMeanwhile(Runnable action) {
        model.whenChangedMeanwhile(action);
    }

    /** Called once the change is stored, even if the window was closed meanwhile. */
    public void whenSaved(Runnable action) {
        model.whenSaved(action);
    }

    @FXML
    void save() {
        model.save();
    }

    @FXML
    void close() {
        if (model.busyProperty().get()) {
            return;
        }
        root.getScene().getWindow().hide();
    }

    private String money(Money money) {
        return MoneyFormat.format(money, messages.locale());
    }

    private static void showWhen(Node node, ObservableValue<Boolean> shown) {
        node.visibleProperty().bind(shown);
        node.managedProperty().bind(shown);
    }
}

package com.twister.desktop.order;

import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

/**
 * Asks why an order is cancelled or why the customer declined its estimate; the reason is required and goes into the
 * order's history.
 */
@FxView
public class CancelOrderDialog implements SuspendableDialog {

    private final FxMessages messages;
    private String confirmed;

    @FXML
    private VBox root;

    @FXML
    private Label prompt;

    @FXML
    private TextArea reason;

    @FXML
    private Button ok;

    public CancelOrderDialog(FxMessages messages) {
        this.messages = messages;
    }

    @FXML
    void initialize() {
        ok.disableProperty()
                .bind(Bindings.createBooleanBinding(() -> reason.getText().isBlank(), reason.textProperty()));
    }

    /** A cancelled order is never handed over, so an order in approval is pointed to the other way to end it. */
    public void forOrder(OrderNumber number, OrderStatus status) {
        String key = status == OrderStatus.APPROVAL ? "cancelDialog.promptInApproval" : "cancelDialog.prompt";
        prompt.setText(messages.get(key, number.toString()));
    }

    public void forDeclinedEstimate(OrderNumber number) {
        prompt.setText(messages.get("declineEstimateDialog.prompt", number.toString()));
        ok.setText(messages.get("declineEstimateDialog.confirm"));
    }

    /** The reason the user confirmed, empty if they closed the window instead. */
    public Optional<String> reason() {
        return Optional.ofNullable(confirmed);
    }

    @FXML
    void confirm() {
        if (!reason.getText().isBlank()) {
            confirmed = reason.getText().strip();
            close();
        }
    }

    @FXML
    void close() {
        root.getScene().getWindow().hide();
    }
}

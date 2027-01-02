package com.twister.desktop.order;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.OrderTexts;
import com.twister.domain.shared.DomainException;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

/**
 * Asks for the reason of a step that ends an order or takes it back; the reason is required and goes into the order's
 * history.
 */
@FxView
public class OrderReasonDialog implements SuspendableDialog {

    private final FxMessages messages;
    private final StringProperty errorKey = new SimpleStringProperty();
    private String confirmed;

    @FXML
    private VBox root;

    @FXML
    private Label prompt;

    @FXML
    private TextArea reason;

    @FXML
    private Label error;

    @FXML
    private Button ok;

    public OrderReasonDialog(FxMessages messages) {
        this.messages = messages;
    }

    @FXML
    void initialize() {
        MessageLabels.bindCollapsing(error, errorKey, messages);
        reason.textProperty().addListener((observable, before, now) -> errorKey.set(null));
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

    /** @param status where the order goes back from: an estimate in approval, or a ready order nothing was done on */
    public void forReturnToDiagnosis(OrderNumber number, OrderStatus status) {
        String key = status == OrderStatus.APPROVAL
                ? "returnToDiagnosisDialog.promptInApproval"
                : "returnToDiagnosisDialog.prompt";
        undo(messages.get(key, number.toString()), "returnToDiagnosisDialog.confirm");
    }

    public void forReopenedItem(String serviceName) {
        undo(messages.get("reopenItemDialog.prompt", serviceName), "reopenItemDialog.confirm");
    }

    // Nothing is lost by these steps, so the button does not warn.
    private void undo(String text, String confirmKey) {
        prompt.setText(text);
        ok.setText(messages.get(confirmKey));
        ok.getStyleClass().remove("danger");
        ok.getStyleClass().add("accent");
    }

    /** The reason the user confirmed, empty if they closed the window instead. */
    public Optional<String> reason() {
        return Optional.ofNullable(confirmed);
    }

    @FXML
    void confirm() {
        String given;
        try {
            given = OrderTexts.reason(reason.getText());
        } catch (DomainException tooLong) {
            // Checked before the window closes, so that the text can be shortened here.
            errorKey.set(tooLong.messageKey());
            return;
        }
        if (given != null) {
            confirmed = given;
            close();
        }
    }

    @FXML
    void close() {
        DialogWindow.close(root);
    }
}

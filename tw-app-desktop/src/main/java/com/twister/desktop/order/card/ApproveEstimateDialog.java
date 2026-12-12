package com.twister.desktop.order.card;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.order.ApprovalChannel;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.order.OrderCard;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * The window to record the customer's approval of the estimate or of one extra work item; see
 * {@link ApproveEstimateDialogViewModel}.
 */
@FxView
public class ApproveEstimateDialog {

    private final ApproveEstimateDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label subject;

    @FXML
    private Label service;

    @FXML
    private Label total;

    @FXML
    private ComboBox<ApprovalChannel> channel;

    @FXML
    private TextField approvedBy;

    @FXML
    private Label error;

    @FXML
    private Button saveButton;

    @FXML
    private Button cancelButton;

    public ApproveEstimateDialog(ApproveEstimateDialogViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        total.textProperty()
                .bind(Bindings.createStringBinding(
                        () -> model.totalProperty().get() == null
                                ? ""
                                : MoneyFormat.format(model.totalProperty().get(), messages.locale()),
                        model.totalProperty()));
        channel.setItems(model.channels());
        channel.setConverter(new StringConverter<>() {
            @Override
            public String toString(ApprovalChannel value) {
                return value == null ? "" : messages.get("order.approvalChannel." + value.name());
            }

            @Override
            public ApprovalChannel fromString(String text) {
                throw new UnsupportedOperationException("the channel is picked, not typed");
            }
        });
        channel.valueProperty().bindBidirectional(model.channelProperty());
        approvedBy.textProperty().bindBidirectional(model.approvedByProperty());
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

    public void prepare(OrderCard card) {
        model.prepare(card);
    }

    /** The window stays open with the input and the stored total; the action refreshes what is behind it. */
    public void whenChangedMeanwhile(Runnable action) {
        model.whenChangedMeanwhile(action);
    }

    /** Called once the approval is stored, even if the window was closed meanwhile. */
    public void whenSaved(Runnable action) {
        model.whenSaved(action);
    }

    /** For one proposed extra work item instead of the estimate: shows the item's service and total. */
    public void prepareExtraWork(OrderCard card, OrderCard.Item item) {
        model.prepareExtraWork(card, item);
        subject.setText(messages.get("approveDialog.extraWork"));
        service.setText(item.serviceTypeName() == null ? messages.get("orderCard.unknown") : item.serviceTypeName());
        service.setVisible(true);
        service.setManaged(true);
    }

    /** Whether the approval was stored before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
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
}

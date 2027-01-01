package com.twister.desktop.order.card;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.MoneyLabel;
import com.twister.domain.order.ApprovalChannel;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.order.OrderCard;
import java.util.EnumMap;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The window to record the customer's approval of the estimate or of one extra work item; see
 * {@link ApproveEstimateDialogViewModel}.
 */
@FxView
public class ApproveEstimateDialog implements SuspendableDialog {

    private final ApproveEstimateDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label subject;

    @FXML
    private ScrollPane scope;

    @FXML
    private VBox items;

    @FXML
    private Label total;

    @FXML
    private HBox feeRow;

    @FXML
    private Label fee;

    @FXML
    private FlowPane channels;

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
        scope.visibleProperty().bind(model.itemsProperty().map(shown -> !shown.isEmpty()));
        scope.managedProperty().bind(scope.visibleProperty());
        model.itemsProperty()
                .addListener((observable, before, shown) -> items.getChildren()
                        .setAll(shown.stream().map(this::itemRow).toList()));
        subject.textProperty()
                .bind(Bindings.when(model.extraWorkProperty().isNull())
                        .then(messages.get("approveDialog.total"))
                        .otherwise(messages.get("approveDialog.extraWork")));
        total.textProperty().bind(model.totalProperty().map(amount -> MoneyFormat.format(amount, messages.locale())));
        fee.textProperty().bind(model.feeProperty().map(amount -> MoneyFormat.format(amount, messages.locale())));
        feeRow.visibleProperty().bind(model.feeProperty().isNotNull());
        feeRow.managedProperty().bind(feeRow.visibleProperty());
        bindChannels();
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

    // The parts under the service tell apart two jobs of the same service and price.
    private HBox itemRow(OrderCard.Item item) {
        var name =
                new Label(item.serviceTypeName() == null ? messages.get("orderCard.unknown") : item.serviceTypeName());
        name.setWrapText(true);
        name.setMinHeight(Region.USE_PREF_SIZE);
        name.setMaxWidth(Double.MAX_VALUE);
        var text = new VBox(2, name);
        if (!item.parts().isEmpty()) {
            var parts = new Label(ItemParts.text(item, messages));
            parts.getStyleClass().add("tw-muted");
            parts.setWrapText(true);
            parts.setMinHeight(Region.USE_PREF_SIZE);
            parts.setMaxWidth(Double.MAX_VALUE);
            text.getChildren().add(parts);
        }
        text.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(text, Priority.ALWAYS);

        var amount = new MoneyLabel(messages.locale());
        amount.setMoney(item.total());
        amount.setMinWidth(Region.USE_PREF_SIZE);

        var row = new HBox(8, text, amount);
        row.setAlignment(Pos.BASELINE_LEFT);
        return row;
    }

    private void bindChannels() {
        var group = new ToggleGroup();
        var buttons = new EnumMap<ApprovalChannel, ToggleButton>(ApprovalChannel.class);
        for (ApprovalChannel channel : model.channels()) {
            var button = new ToggleButton(messages.get("order.approvalChannel." + channel.name()));
            button.setMinWidth(Region.USE_PREF_SIZE);
            button.setUserData(channel);
            button.setToggleGroup(group);
            buttons.put(channel, button);
            channels.getChildren().add(button);
        }
        group.selectToggle(buttons.get(model.channelProperty().get()));
        group.selectedToggleProperty()
                .addListener((observable, before, selected) -> model.channelProperty()
                        .set(selected == null ? null : (ApprovalChannel) selected.getUserData()));
        model.channelProperty()
                .addListener((observable, before, selected) -> group.selectToggle(buttons.get(selected)));
    }

    public void prepare(OrderCard card) {
        model.prepare(card);
    }

    /** The window stays open with the input and the stored estimate; the action refreshes the order card. */
    public void whenChangedMeanwhile(Runnable action) {
        model.whenChangedMeanwhile(action);
    }

    /** Called once the approval is stored, even if the window was closed meanwhile. */
    public void whenSaved(Runnable action) {
        model.whenSaved(action);
    }

    /** For one proposed extra work item instead of the estimate: shows the item's service, parts and total. */
    public void prepareExtraWork(OrderCard card, OrderCard.Item item) {
        model.prepareExtraWork(card, item);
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

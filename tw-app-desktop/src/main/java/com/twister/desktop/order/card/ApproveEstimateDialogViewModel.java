package com.twister.desktop.order.card;

import com.twister.desktop.shared.Background;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.Money;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.ApproveEstimateHandler;
import com.twister.workflow.order.ApproveExtraWork;
import com.twister.workflow.order.ApproveExtraWorkHandler;
import com.twister.workflow.order.OrderCard;
import java.util.Arrays;
import java.util.Objects;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Records that the customer approved the estimate, or one item of extra work proposed during the repair: how they did
 * it and who it was.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class ApproveEstimateDialogViewModel {

    private final ApproveEstimateHandler approve;
    private final ApproveExtraWorkHandler approveExtraWork;
    private final Background background;

    // Automatic approvals come only from the threshold, never from staff.
    private final ObservableList<ApprovalChannel> channels =
            FXCollections.observableArrayList(Arrays.stream(ApprovalChannel.values())
                    .filter(channel -> channel != ApprovalChannel.AUTOMATIC)
                    .toList());
    private final ObjectProperty<ApprovalChannel> channel = new SimpleObjectProperty<>(ApprovalChannel.PHONE);
    private final StringProperty approvedBy = new SimpleStringProperty("");
    private final ReadOnlyObjectWrapper<Money> total = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<OrderCard.Item> extraWork = new ReadOnlyObjectWrapper<>();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private Runnable onSaved = () -> {};
    private OrderId orderId;

    public ApproveEstimateDialogViewModel(
            ApproveEstimateHandler approve, ApproveExtraWorkHandler approveExtraWork, Background background) {
        this.approve = approve;
        this.approveExtraWork = approveExtraWork;
        this.background = background;
    }

    /** The order to approve; the customer is the one who usually approves. */
    public void prepare(OrderCard card) {
        orderId = card.order().id();
        approvedBy.set(OrderCardViewModel.customerName(card.order()));
        total.set(card.order().estimateTotal());
        extraWork.set(null);
    }

    /** The proposed extra work item of the order to approve instead of the estimate. */
    public void prepareExtraWork(OrderCard card, OrderCard.Item item) {
        orderId = card.order().id();
        approvedBy.set(OrderCardViewModel.customerName(card.order()));
        total.set(item.total());
        extraWork.set(item);
    }

    /** Stores the approval once: while the use case runs, and after it succeeded, saving again does nothing. */
    public void save() {
        if (busy.get() || saved.get()) {
            return;
        }
        if (channel.get() == null) {
            errorKey.set("approveDialog.channel.missing");
            return;
        }
        OrderId id = orderId;
        ApprovalChannel how = channel.get();
        String who = approvedBy.get().strip();
        WorkItemId itemId = extraWork.get() == null ? null : extraWork.get().id();
        busy.set(true);
        background.run(
                () -> {
                    if (itemId == null) {
                        approve.handle(new ApproveEstimate(id, how, who));
                    } else {
                        approveExtraWork.handle(new ApproveExtraWork(id, itemId, how, who));
                    }
                    return null;
                },
                done -> {
                    busy.set(false);
                    errorKey.set(null);
                    saved.set(true);
                    onSaved.run();
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                });
    }

    /** Called once the approval is stored, even if the window was closed meanwhile. */
    public void whenSaved(Runnable action) {
        onSaved = Objects.requireNonNull(action, "action");
    }

    /** Whether the approval is being stored now; the window keeps open and its buttons wait. */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    public ObservableList<ApprovalChannel> channels() {
        return channels;
    }

    public ObjectProperty<ApprovalChannel> channelProperty() {
        return channel;
    }

    /** Who approved for the customer, as they gave their name. */
    public StringProperty approvedByProperty() {
        return approvedBy;
    }

    /** The estimate total or the extra work item's total being approved. */
    public ReadOnlyObjectProperty<Money> totalProperty() {
        return total.getReadOnlyProperty();
    }

    /** The extra work item being approved, {@code null} when the estimate is. */
    public ReadOnlyObjectProperty<OrderCard.Item> extraWorkProperty() {
        return extraWork.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Becomes true once the approval is stored; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }
}

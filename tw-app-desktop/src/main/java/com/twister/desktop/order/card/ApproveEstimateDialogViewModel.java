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
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OpenOrderHandler;
import com.twister.workflow.order.OrderCard;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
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
 * Records that the customer approved the estimate, or one item of extra work proposed during the repair: how they did
 * it and who it was. The estimate approval names the card version its total came from; if the order changed
 * meanwhile, the window keeps the input and shows the stored scope, total and fee for confirmation.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class ApproveEstimateDialogViewModel {

    // Automatic approvals come only from the threshold, never from staff.
    private static final List<ApprovalChannel> CHANNELS = Arrays.stream(ApprovalChannel.values())
            .filter(channel -> channel != ApprovalChannel.AUTOMATIC)
            .toList();

    private final ApproveEstimateHandler approve;
    private final ApproveExtraWorkHandler approveExtraWork;
    private final OpenOrderHandler open;
    private final Background background;

    private final ObjectProperty<ApprovalChannel> channel = new SimpleObjectProperty<>();
    private final StringProperty approvedBy = new SimpleStringProperty("");
    private final ReadOnlyObjectWrapper<List<OrderCard.Item>> items = new ReadOnlyObjectWrapper<>(List.of());
    private final ReadOnlyObjectWrapper<Money> total = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<Money> fee = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<OrderCard.Item> extraWork = new ReadOnlyObjectWrapper<>();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private Runnable onSaved = () -> {};
    private Runnable onChangedMeanwhile = () -> {};
    private OrderId orderId;
    private long expectedVersion;

    public ApproveEstimateDialogViewModel(
            ApproveEstimateHandler approve,
            ApproveExtraWorkHandler approveExtraWork,
            OpenOrderHandler open,
            Background background) {
        this.approve = approve;
        this.approveExtraWork = approveExtraWork;
        this.open = open;
        this.background = background;
    }

    /** The order to approve; the customer is the one who usually approves. */
    public void prepare(OrderCard card) {
        orderId = card.order().id();
        channel.set(null);
        approvedBy.set(OrderCardViewModel.customerName(card.order()));
        extraWork.set(null);
        showEstimate(card);
    }

    /** The proposed extra work item of the order to approve instead of the estimate. */
    public void prepareExtraWork(OrderCard card, OrderCard.Item item) {
        orderId = card.order().id();
        channel.set(null);
        approvedBy.set(OrderCardViewModel.customerName(card.order()));
        items.set(List.of(item));
        total.set(item.total());
        fee.set(null);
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
        long version = expectedVersion;
        busy.set(true);
        background.run(
                () -> {
                    if (itemId == null) {
                        approve.handle(new ApproveEstimate(id, version, how, who));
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
                    errorKey.set(refused.messageKey());
                    if (itemId == null && "order.stale".equals(refused.messageKey())) {
                        showStoredEstimate(id);
                    } else {
                        busy.set(false);
                    }
                },
                () -> busy.set(false));
    }

    /**
     * Reads the order once so the next confirmation sends the version of the estimate in sight. If the read fails, the
     * old version stays: the next confirmation is refused as stale again and reads once more, so it never approves an
     * estimate the window does not show.
     */
    private void showStoredEstimate(OrderId id) {
        background.run(
                () -> open.handle(new OpenOrder(id)),
                stored -> {
                    showEstimate(stored);
                    busy.set(false);
                    onChangedMeanwhile.run();
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                },
                () -> busy.set(false));
    }

    private void showEstimate(OrderCard card) {
        expectedVersion = card.order().version();
        items.set(OrderCardViewModel.activeItems(card));
        total.set(card.order().estimateTotal());
        Money diagnosisFee = card.diagnosis() == null ? null : card.diagnosis().fee();
        fee.set(Money.ZERO.equals(diagnosisFee) ? null : diagnosisFee);
    }

    /** Called when the approval was refused because the order changed meanwhile, so that the card shows it too. */
    public void whenChangedMeanwhile(Runnable action) {
        onChangedMeanwhile = Objects.requireNonNull(action, "action");
    }

    /** Called once the approval is stored, even if the window was closed meanwhile. */
    public void whenSaved(Runnable action) {
        onSaved = Objects.requireNonNull(action, "action");
    }

    /** Whether the approval is being stored now; the window keeps open and its buttons wait. */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    public List<ApprovalChannel> channels() {
        return CHANNELS;
    }

    public ObjectProperty<ApprovalChannel> channelProperty() {
        return channel;
    }

    /** Who approved for the customer, as they gave their name. */
    public StringProperty approvedByProperty() {
        return approvedBy;
    }

    public ReadOnlyObjectProperty<List<OrderCard.Item>> itemsProperty() {
        return items.getReadOnlyProperty();
    }

    /** The estimate total or the extra work item's total being approved. */
    public ReadOnlyObjectProperty<Money> totalProperty() {
        return total.getReadOnlyProperty();
    }

    /** The separate diagnosis charge, or {@code null} when the dialog omits it. */
    public ReadOnlyObjectProperty<Money> feeProperty() {
        return fee.getReadOnlyProperty();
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

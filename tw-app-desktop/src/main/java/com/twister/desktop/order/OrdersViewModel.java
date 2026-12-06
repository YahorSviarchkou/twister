package com.twister.desktop.order;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.IntakeStarter;
import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.order.Board;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.CancelOrder;
import com.twister.workflow.order.CancelOrderHandler;
import com.twister.workflow.order.ShowBoard;
import com.twister.workflow.order.ShowBoardHandler;
import com.twister.workflow.shared.CurrentActor;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The orders table: the orders of the chosen status groups that match the search, a page at a time, read again
 * whenever orders change while the table is on the screen; and a new order for whoever may accept one.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class OrdersViewModel {

    /** Rows loaded at a time; the table asks for more. */
    static final int PAGE = 100;

    private final ShowBoardHandler showBoard;
    private final CancelOrderHandler cancel;
    private final OrdersChangedRelay changes;
    private final AccessPolicy access;
    private final CurrentActor actor;
    private final Background background;

    private final ObservableList<BoardRow> rows = FXCollections.observableArrayList();
    private final IntegerProperty total = new SimpleIntegerProperty();
    private final Map<StatusGroup, BooleanProperty> groups = new EnumMap<>(StatusGroup.class);
    private final StringProperty errorKey = new SimpleStringProperty();
    private final StringProperty doneKey = new SimpleStringProperty();
    private final BooleanProperty mayStartOrder = new SimpleBooleanProperty();
    // A strong reference of its own: the relay is told to forget exactly this object.
    private final Consumer<Set<OrderId>> onChanged = changed -> refresh();

    private String text = "";
    private Consumer<OrderId> opener = id -> {};
    private IntakeStarter intake;
    private boolean started;
    // Each request takes the next number; an answer to an older one is stale and dropped.
    private long requests;
    private boolean loading;
    private boolean refreshAfterLoad;

    public OrdersViewModel(
            ShowBoardHandler showBoard,
            CancelOrderHandler cancel,
            OrdersChangedRelay changes,
            AccessPolicy access,
            CurrentActor actor,
            Background background) {
        this.showBoard = showBoard;
        this.cancel = cancel;
        this.changes = changes;
        this.access = access;
        this.actor = actor;
        this.background = background;
        for (StatusGroup group : StatusGroup.values()) {
            var shown = new SimpleBooleanProperty(group == StatusGroup.ACTIVE || group == StatusGroup.READY);
            shown.addListener((observable, before, now) -> filterChanged());
            groups.put(group, shown);
        }
    }

    /**
     * The table is on the screen: works out whether the person may start an order, loads the first page, or what was
     * shown before, and follows changes.
     */
    public void shown() {
        mayStartOrder.set(intake != null && access.allows(actor.current(), Permission.ORDER_ACCEPT));
        changes.subscribe(onChanged);
        if (started) {
            refresh();
        } else {
            started = true;
            loadFirstPage();
        }
    }

    /** The table left the screen, for another screen or the order card: changes no longer concern it. */
    public void hidden() {
        changes.unsubscribe(onChanged);
    }

    /**
     * Searches from the first page. Parsing is left to {@link ShowBoard}: a number, phone digits or name words.
     *
     * @param text blank for every order of the chosen groups
     */
    public void search(String text) {
        String next = text == null ? "" : text.strip();
        if (next.equals(this.text)) {
            return;
        }
        this.text = next;
        filterChanged();
    }

    public void showMore() {
        if (rows.size() < total.get()) {
            request(PAGE, rows.size(), true);
        }
    }

    /** Reads the rows shown again, as many as are shown now, so the list does not shrink under the user. */
    public void refresh() {
        if (!started) {
            return;
        }
        if (loading) {
            refreshAfterLoad = true;
            return;
        }
        request(Math.max(rows.size(), PAGE), 0, false);
    }

    /** Opens the order card through what {@link #setOpener} gave. */
    public void openOrder(OrderId id) {
        if (id != null) {
            opener.accept(id);
        }
    }

    /** What opening an order does: the screen decides where its card appears. */
    public void setOpener(Consumer<OrderId> opener) {
        this.opener = Objects.requireNonNull(opener);
    }

    /**
     * Where a new order starts; {@code null} while the app has no intake, which hides the button. Set it before
     * {@link #shown()}.
     */
    public void setIntakeStarter(IntakeStarter intake) {
        this.intake = intake;
    }

    /** Opens the intake of a new order, if the person may accept orders. */
    public void startOrder() {
        if (mayStartOrder.get()) {
            intake.start();
        }
    }

    /** Whether the signed-in person may cancel orders at all; the menu entry is offered only then. */
    public boolean mayCancel() {
        return access.allows(actor.current(), Permission.ORDER_CANCEL);
    }

    /** Whether this order can be cancelled by this person now. */
    public boolean canCancel(BoardRow row) {
        return row != null && cancellable(row.status()) && mayCancel();
    }

    /** Cancels the order with the reason the user gave, then shows the table as stored. */
    public void cancel(BoardRow row, String reason) {
        if (row == null) {
            return;
        }
        errorKey.set(null);
        background.run(
                () -> {
                    cancel.handle(new CancelOrder(row.id(), reason));
                    return null;
                },
                done -> {
                    doneKey.set(null);
                    doneKey.set("orders.cancelled");
                    refresh();
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    /** The customer as one line, surname first. */
    // TODO(tw-60): the order of the name parts comes from the selected language.
    public static String customerName(BoardRow row) {
        return Stream.of(row.customerSurname(), row.customerName(), row.customerPatronymic())
                .filter(part -> part != null && !part.isBlank())
                .collect(Collectors.joining(" "));
    }

    private static boolean cancellable(OrderStatus status) {
        // The state machine cancels from these statuses only; the use case refuses the others anyway.
        return StatusGroup.ACTIVE.contains(status);
    }

    private void filterChanged() {
        if (started) {
            loadFirstPage();
        }
    }

    private void loadFirstPage() {
        refreshAfterLoad = false;
        request(PAGE, 0, false);
    }

    private void request(int limit, int offset, boolean append) {
        long request = ++requests;
        Set<OrderStatus> statuses = chosenStatuses();
        if (statuses.isEmpty()) {
            // ShowBoard reads no statuses as every status; no group chosen here means nothing to show.
            loading = false;
            rows.clear();
            total.set(0);
            return;
        }
        loading = true;
        errorKey.set(null);
        background.run(
                () -> showBoard.handle(new ShowBoard(statuses, text, limit, offset)),
                board -> {
                    if (request == requests) {
                        show(board, append);
                    }
                },
                refused -> {
                    if (request == requests) {
                        loading = false;
                        errorKey.set(refused.messageKey());
                    }
                });
    }

    private void show(Board board, boolean append) {
        loading = false;
        if (append) {
            rows.addAll(board.rows());
        } else {
            rows.setAll(board.rows());
        }
        total.set(board.total());
        if (refreshAfterLoad) {
            refreshAfterLoad = false;
            refresh();
        }
    }

    private Set<OrderStatus> chosenStatuses() {
        Set<OrderStatus> statuses = EnumSet.noneOf(OrderStatus.class);
        groups.forEach((group, shown) -> {
            if (shown.get()) {
                statuses.addAll(group.statuses());
            }
        });
        return statuses;
    }

    public ObservableList<BoardRow> rows() {
        return rows;
    }

    /** How many orders match the filter in all pages. */
    public IntegerProperty totalProperty() {
        return total;
    }

    public BooleanBinding moreAvailable() {
        return Bindings.createBooleanBinding(() -> rows.size() < total.get(), rows, total);
    }

    /** Whether the orders of this group are shown; Active and Ready at first. */
    public BooleanProperty groupProperty(StatusGroup group) {
        return groups.get(group);
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Whether the app has an intake and the person may accept orders; known once shown. */
    public BooleanProperty mayStartOrderProperty() {
        return mayStartOrder;
    }

    /** The message key of the last success, set again for each one. */
    public StringProperty doneKeyProperty() {
        return doneKey;
    }
}

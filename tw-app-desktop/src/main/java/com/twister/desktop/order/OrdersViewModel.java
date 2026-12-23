package com.twister.desktop.order;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.EmptyList;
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
import java.util.List;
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
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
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
 * whenever orders change while the table is on the screen.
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
    private final ReadOnlyBooleanWrapper mayStartOrder = new ReadOnlyBooleanWrapper();
    private final ReadOnlyObjectWrapper<EmptyList> empty = new ReadOnlyObjectWrapper<>();
    // A strong reference of its own: the relay is told to forget exactly this object.
    private final Consumer<Set<OrderId>> onChanged = changed -> refresh();

    private String text = "";
    private Consumer<OrderId> opener = id -> {};
    private IntakeStarter intake;
    private boolean started;
    // Set while several groups change at once, so they are read once at the end.
    private boolean regrouping;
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
            shown.addListener((observable, before, now) -> {
                if (!regrouping) {
                    filterChanged();
                }
            });
            groups.put(group, shown);
        }
    }

    /** The table is on the screen: loads the first page, or what was shown before, and follows changes. */
    public void shown() {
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

    /** Empties the search and keeps the chosen groups. */
    public void clearSearch() {
        search("");
    }

    /** Chooses every status group, read once. */
    public void showAllStatuses() {
        regrouping = true;
        try {
            groups.values().forEach(shown -> shown.set(true));
        } finally {
            regrouping = false;
        }
        filterChanged();
    }

    public void showMore() {
        if (!loading && rows.size() < total.get()) {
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

    /** Whether the signed-in person may cancel orders at all; the menu entry is offered only then. */
    public boolean mayCancel() {
        return access.allows(actor.current(), Permission.ORDER_CANCEL);
    }

    /**
     * Where a new order starts; {@code null} while the app has no intake, which hides the button of the empty table.
     */
    public void setIntakeStarter(IntakeStarter intake) {
        this.intake = intake;
    }

    /** Opens the intake of a new order over the table, if this person may. */
    public void startOrder() {
        if (intake != null && access.allows(actor.current(), Permission.ORDER_ACCEPT)) {
            intake.start();
        }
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
                    cancel.handle(new CancelOrder(row.id(), row.version(), reason));
                    return null;
                },
                done -> {
                    doneKey.set(null);
                    doneKey.set("orders.cancelled");
                    refresh();
                },
                refused -> {
                    if ("order.stale".equals(refused.messageKey())) {
                        refresh();
                    }
                    errorKey.set(refused.messageKey());
                });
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
        String searched = text;
        loading = true;
        errorKey.set(null);
        background.run(
                () -> read(statuses, searched, limit, offset, append),
                loaded -> {
                    if (request == requests) {
                        show(loaded, append);
                    }
                },
                refused -> {
                    if (request == requests) {
                        loading = false;
                        errorKey.set(refused.messageKey());
                        refreshIfQueued();
                    }
                },
                () -> {
                    if (request == requests) {
                        loading = false;
                        refreshIfQueued();
                    }
                });
    }

    private Loaded read(Set<OrderStatus> statuses, String searched, int limit, int offset, boolean append) {
        // ShowBoard reads no statuses as every status; no group chosen here means no rows.
        Board board = statuses.isEmpty()
                ? new Board(List.of(), 0)
                : showBoard.handle(new ShowBoard(statuses, searched, limit, offset));
        boolean mayAccept = access.allows(actor.current(), Permission.ORDER_ACCEPT);
        if (append || board.total() > 0) {
            return new Loaded(board, null, mayAccept);
        }
        if (!searched.isEmpty()) {
            boolean hiddenMatch = statuses.size() < OrderStatus.values().length
                    && showBoard.handle(new ShowBoard(Set.of(), searched, 1, 0)).total() > 0;
            return new Loaded(board, hiddenMatch ? EmptyList.FILTERED_OUT : EmptyList.notFound(searched), mayAccept);
        }
        // The groups hid every order, or there is none to hide: one row of any status tells which.
        boolean anyOrder = showBoard.handle(new ShowBoard(Set.of(), "", 1, 0)).total() > 0;
        return new Loaded(board, anyOrder ? EmptyList.FILTERED_OUT : EmptyList.NOTHING_YET, mayAccept);
    }

    private void show(Loaded loaded, boolean append) {
        loading = false;
        mayStartOrder.set(intake != null && loaded.mayAccept());
        Board board = loaded.board();
        if (append) {
            rows.addAll(board.rows());
        } else {
            rows.setAll(board.rows());
            empty.set(loaded.empty());
        }
        total.set(board.total());
        refreshIfQueued();
    }

    private void refreshIfQueued() {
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

    /** Whether this app has an intake and the person at the last load could accept orders. */
    public ReadOnlyBooleanProperty mayStartOrderProperty() {
        return mayStartOrder.getReadOnlyProperty();
    }

    /** Why the table is empty, {@code null} while it has rows or before the first read. */
    public ReadOnlyObjectProperty<EmptyList> emptyProperty() {
        return empty.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The message key of the last success, set again for each one. */
    public StringProperty doneKeyProperty() {
        return doneKey;
    }

    private record Loaded(Board board, EmptyList empty, boolean mayAccept) {}
}

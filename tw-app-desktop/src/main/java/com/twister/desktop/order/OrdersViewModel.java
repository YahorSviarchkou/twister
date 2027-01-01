package com.twister.desktop.order;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.EmptyList;
import com.twister.desktop.shared.IntakeStarter;
import com.twister.desktop.shared.OrderOpener;
import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.order.Board;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.CancelOrder;
import com.twister.workflow.order.CancelOrderHandler;
import com.twister.workflow.order.DueFilter;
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
 * The orders table: the orders of the chosen status groups, or of the {@link OrdersPreset} another screen opened it
 * with, that match the search, a page at a time, read again whenever orders change while the table is on the screen.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class OrdersViewModel {

    /** Rows loaded at a time; the table asks for more. */
    static final int PAGE = 100;

    private final ShowBoardHandler showBoard;
    private final CancelOrderHandler cancel;
    private final OrderOpener byNumber;
    private final OrdersChangedRelay changes;
    private final AccessPolicy access;
    private final CurrentActor actor;
    private final Background background;

    private final ObservableList<BoardRow> rows = FXCollections.observableArrayList();
    private final IntegerProperty total = new SimpleIntegerProperty();
    private final Map<StatusGroup, BooleanProperty> groups = new EnumMap<>(StatusGroup.class);
    private final ReadOnlyObjectWrapper<OrdersPreset> preset = new ReadOnlyObjectWrapper<>();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final StringProperty doneKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper mayStartOrder = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper amountsDue = new ReadOnlyBooleanWrapper();
    private final ReadOnlyObjectWrapper<EmptyList> empty = new ReadOnlyObjectWrapper<>();
    // A strong reference of its own: the relay is told to forget exactly this object.
    private final Consumer<Set<OrderId>> onChanged = changed -> refresh();

    private String text = "";
    // The groups to return to when the preset is removed; while it is active none is chosen.
    private Set<StatusGroup> groupsBeforePreset = Set.of();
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
            OrderOpener byNumber,
            OrdersChangedRelay changes,
            AccessPolicy access,
            CurrentActor actor,
            Background background) {
        this.showBoard = showBoard;
        this.cancel = cancel;
        this.byNumber = byNumber;
        this.changes = changes;
        this.access = access;
        this.actor = actor;
        this.background = background;
        for (StatusGroup group : StatusGroup.values()) {
            var shown = new SimpleBooleanProperty(group == StatusGroup.ACTIVE || group == StatusGroup.READY);
            shown.addListener((observable, before, now) -> {
                if (!regrouping) {
                    // Choosing a group drops the preset, so exactly that group is shown.
                    preset.set(null);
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
     * @param text blank for every order of the chosen groups or the preset
     */
    public void search(String text) {
        String next = text == null ? "" : text.strip();
        if (next.equals(this.text)) {
            return;
        }
        this.text = next;
        filterChanged();
    }

    /**
     * Searches at once, and opens the card when the text is the whole number of an order: the table shows only the
     * chosen statuses, but a scanned tag may belong to any.
     */
    public void submit(String text) {
        search(text);
        byNumber.open(this.text, opened -> {}, errorKey::set);
    }

    /** Empties the search and keeps the chosen groups or the preset. */
    public void clearSearch() {
        search("");
    }

    /** Chooses every status group, read once. */
    public void showAllStatuses() {
        preset.set(null);
        choose(EnumSet.allOf(StatusGroup.class));
        filterChanged();
    }

    /** Shows the orders of the preset instead of the chosen groups, from the first page and without a search. */
    public void show(OrdersPreset preset) {
        Objects.requireNonNull(preset);
        if (this.preset.get() == null) {
            groupsBeforePreset = chosenGroups();
        }
        choose(Set.of());
        this.preset.set(preset);
        text = "";
        filterChanged();
    }

    /** Removes the preset and returns to the groups chosen before it; the search stays. */
    public void clearPreset() {
        if (preset.get() == null) {
            return;
        }
        preset.set(null);
        choose(groupsBeforePreset);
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

    /** Whether nobody has priced the work yet, which is not the same as work for nothing. */
    public static boolean awaitsEstimate(BoardRow row) {
        return (row.status() == OrderStatus.ACCEPTED || row.status() == OrderStatus.DIAGNOSIS)
                && row.estimateTotal().equals(Money.ZERO);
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
        Filter filter = filter();
        String searched = text;
        loading = true;
        errorKey.set(null);
        background.run(
                () -> read(filter, searched, limit, offset, append),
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

    private Loaded read(Filter filter, String searched, int limit, int offset, boolean append) {
        Board board = filter.nothing()
                ? new Board(List.of(), 0)
                : showBoard.handle(
                        new ShowBoard(filter.statuses(), searched, limit, offset, filter.due(), filter.owed()));
        boolean mayAccept = access.allows(actor.current(), Permission.ORDER_ACCEPT);
        if (append || board.total() > 0) {
            return new Loaded(board, null, mayAccept, filter.owed());
        }
        if (!searched.isEmpty()) {
            boolean hiddenMatch = !filter.everything() && anyOrder(searched);
            EmptyList empty = hiddenMatch ? EmptyList.FILTERED_OUT : EmptyList.notFound(searched);
            return new Loaded(board, empty, mayAccept, filter.owed());
        }
        // The filter hid every order, or there is none to hide.
        EmptyList empty = anyOrder("") ? EmptyList.FILTERED_OUT : EmptyList.NOTHING_YET;
        return new Loaded(board, empty, mayAccept, filter.owed());
    }

    // One row of any status and due date tells whether there is an order that matches the search.
    private boolean anyOrder(String searched) {
        return showBoard.handle(new ShowBoard(Set.of(), searched, 1, 0)).total() > 0;
    }

    private void show(Loaded loaded, boolean append) {
        loading = false;
        mayStartOrder.set(intake != null && loaded.mayAccept());
        Board board = loaded.board();
        amountsDue.set(loaded.owed());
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

    private Filter filter() {
        OrdersPreset active = preset.get();
        if (active != null) {
            return new Filter(active.statuses(), active.due(), active.owed(), false);
        }
        Set<OrderStatus> statuses = EnumSet.noneOf(OrderStatus.class);
        chosenGroups().forEach(group -> statuses.addAll(group.statuses()));
        // ShowBoard reads no statuses as every status; no group chosen here means no rows.
        return new Filter(statuses, null, false, statuses.isEmpty());
    }

    private Set<StatusGroup> chosenGroups() {
        Set<StatusGroup> chosen = EnumSet.noneOf(StatusGroup.class);
        groups.forEach((group, shown) -> {
            if (shown.get()) {
                chosen.add(group);
            }
        });
        return chosen;
    }

    private void choose(Set<StatusGroup> chosen) {
        regrouping = true;
        try {
            groups.forEach((group, shown) -> shown.set(chosen.contains(group)));
        } finally {
            regrouping = false;
        }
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

    /**
     * Whether the rows in the table are debts, shown with what is due instead of the estimate. It changes with the
     * rows, not with the filter, so that no old estimate stands under the heading of a debt while the rows are read.
     */
    public ReadOnlyBooleanProperty amountsDueProperty() {
        return amountsDue.getReadOnlyProperty();
    }

    /** The preset the table shows instead of the groups, {@code null} without one. */
    public ReadOnlyObjectProperty<OrdersPreset> presetProperty() {
        return preset.getReadOnlyProperty();
    }

    /**
     * Whether the orders of this group are shown; Active and Ready at first, none while a preset is active. Setting one
     * then drops the preset.
     */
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

    /** @param nothing no group is chosen, so there is nothing to read */
    private record Filter(Set<OrderStatus> statuses, DueFilter due, boolean owed, boolean nothing) {

        boolean everything() {
            return due == null
                    && !owed
                    && !nothing
                    && (statuses.isEmpty() || statuses.size() == OrderStatus.values().length);
        }
    }

    private record Loaded(Board board, EmptyList empty, boolean mayAccept, boolean owed) {}
}

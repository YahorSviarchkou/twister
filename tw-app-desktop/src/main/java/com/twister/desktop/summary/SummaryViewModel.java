package com.twister.desktop.summary;

import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.order.OrdersChangedRelay;
import com.twister.desktop.shared.Background;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.workflow.order.ShowSummary;
import com.twister.workflow.order.ShowSummaryHandler;
import com.twister.workflow.order.Summary;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.value.ChangeListener;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The summary of the workshop's orders. While it is on the screen it is read again when orders change, someone signs
 * in or the workshop's day changes; the last answer stays until the next one arrives.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class SummaryViewModel {

    /** The most orders in each list; the orders table shows the others. */
    static final int ROWS = 5;

    private final ShowSummaryHandler showSummary;
    private final OrdersChangedRelay changes;
    private final DesktopSession session;
    private final Clock clock;
    private final Background background;

    private final ReadOnlyObjectWrapper<Summary> summary = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper errorKey = new ReadOnlyStringWrapper();
    // Strong references of their own: the relay and the session, which outlive this screen, forget exactly these.
    private final Consumer<Set<OrderId>> onChanged = changed -> refresh();
    private final ChangeListener<Number> onSession = (observable, before, now) -> startOver();

    private boolean shown;
    // Each request takes the next number; an answer to an older one is stale and dropped.
    private long requests;
    private boolean loading;
    private boolean refreshAfterLoad;
    private LocalDate dayTried;

    public SummaryViewModel(
            ShowSummaryHandler showSummary,
            OrdersChangedRelay changes,
            DesktopSession session,
            Clock clock,
            Background background) {
        this.showSummary = showSummary;
        this.changes = changes;
        this.session = session;
        this.clock = clock;
        this.background = background;
    }

    /** The summary is on the screen: reads it and follows what changes it. */
    public void shown() {
        if (shown) {
            return;
        }
        shown = true;
        changes.subscribe(onChanged);
        session.generationProperty().addListener(onSession);
        startOver();
    }

    /** The summary left the screen, for another screen or an order card. */
    public void hidden() {
        shown = false;
        changes.unsubscribe(onChanged);
        session.generationProperty().removeListener(onSession);
        dropAnswers();
    }

    /** Reads the summary again if it is on the screen and someone is signed in, once more after a read under way. */
    public void refresh() {
        // Locked, the summary stays under the sign-in screen: signing in reads it.
        if (!shown || session.signedIn().isEmpty()) {
            return;
        }
        if (loading) {
            refreshAfterLoad = true;
            return;
        }
        request();
    }

    /**
     * Reads the summary again if the workshop's day is no longer the one it was read for: other orders are overdue and
     * due now. The view asks about once a minute.
     */
    public void checkDay() {
        Summary known = summary.get();
        if (!shown || loading || known == null || session.signedIn().isEmpty()) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        // Tried once a day: a read that keeps failing must not show an error every minute.
        if (!today.equals(known.today()) && !today.equals(dayTried)) {
            dayTried = today;
            refresh();
        }
    }

    // Someone signed in or out, or the screen came back: what was asked before is not for now.
    private void startOver() {
        dropAnswers();
        refresh();
    }

    private void dropAnswers() {
        requests++;
        loading = false;
        refreshAfterLoad = false;
    }

    private void request() {
        long request = ++requests;
        long generation = session.generation();
        loading = true;
        errorKey.set(null);
        background.run(
                () -> showSummary.handle(new ShowSummary(ROWS)),
                loaded -> answered(request, generation, () -> summary.set(loaded)),
                refused -> answered(request, generation, () -> errorKey.set(refused.messageKey())),
                () -> answered(request, generation, () -> {}));
    }

    private void answered(long request, long generation, Runnable show) {
        // The session may have changed already while its listener still waits for the FX thread.
        if (request != requests || !session.isCurrent(generation)) {
            return;
        }
        loading = false;
        show.run();
        if (refreshAfterLoad) {
            refreshAfterLoad = false;
            refresh();
        }
    }

    /** The last summary read, {@code null} before the first. */
    public ReadOnlyObjectProperty<Summary> summaryProperty() {
        return summary.getReadOnlyProperty();
    }

    /** Whether more orders are due today or overdue than the list shows. */
    public boolean moreDue() {
        Summary now = summary.get();
        return now != null
                && now.counts().overdue() + now.counts().dueToday() > now.due().size();
    }

    /** Whether more orders wait for parts than the list shows. */
    public boolean moreWaiting() {
        Summary now = summary.get();
        return now != null
                && now.counts().byStatus().get(OrderStatus.WAITING_FOR_PARTS)
                        > now.waiting().size();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public ReadOnlyStringProperty errorKeyProperty() {
        return errorKey.getReadOnlyProperty();
    }
}

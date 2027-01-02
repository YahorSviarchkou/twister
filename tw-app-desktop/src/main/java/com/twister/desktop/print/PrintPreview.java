package com.twister.desktop.print;

import com.twister.desktop.workshop.WorkshopView;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.navigation.Navigator;
import org.springframework.stereotype.Component;

/**
 * Opens the print preview of an order's documents, for the intake and the order card. Printing is always a button,
 * never automatic (seq-1-bike-intake shows the target, where a print plugin prints on its own).
 */
@Component
public class PrintPreview {

    private final Dialogs dialogs;
    private final Navigator navigator;
    private final Notifier notifier;

    public PrintPreview(Dialogs dialogs, Navigator navigator, Notifier notifier) {
        this.dialogs = dialogs;
        this.navigator = navigator;
        this.notifier = notifier;
    }

    /**
     * Shows the intake receipt and the tag right after the intake and waits until the preview closes; call it on the
     * FX thread.
     *
     * @return whether the documents went to the printer; the next print is then {@link #openAgain another one}
     */
    public boolean open(OrderId orderId) {
        return open(orderId, false);
    }

    /** Like {@link #open}, later: the receipt says that it was printed again and when. */
    public void openAgain(OrderId orderId) {
        open(orderId, true);
    }

    private boolean open(OrderId orderId, boolean reprint) {
        var dialog = dialogs.showModal(
                PrintPreviewDialog.class, "print.title", preview -> preview.prepare(orderId, reprint));
        if (dialog.printed()) {
            notifier.success("print.printed");
        }
        return closed(dialog);
    }

    /** Shows the receipt of the completed work, for an order that is ready or handed over. */
    public void openWorkReceipt(OrderId orderId) {
        var dialog = dialogs.showModal(
                PrintPreviewDialog.class, "print.work.print", preview -> preview.prepareWorkReceipt(orderId));
        if (dialog.printed()) {
            notifier.success("print.work.printed");
        }
        closed(dialog);
    }

    private boolean closed(PrintPreviewDialog dialog) {
        if (dialog.workshopWanted()) {
            navigator.leaveFor(WorkshopView.class);
        }
        return dialog.printed();
    }
}

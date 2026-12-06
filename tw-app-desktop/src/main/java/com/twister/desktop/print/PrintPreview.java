package com.twister.desktop.print;

import com.twister.desktop.workshop.WorkshopView;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.navigation.Navigator;
import org.springframework.stereotype.Component;

/**
 * Opens the print preview of an order's intake receipt and tag, for the intake and the order card. Printing is
 * always a button, never automatic (seq-1-bike-intake shows the target, where a print plugin prints on its own).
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

    /** Shows the preview and waits until it closes; call it on the FX thread. */
    public void open(OrderId orderId) {
        var dialog = dialogs.showModal(PrintPreviewDialog.class, "print.title", preview -> preview.prepare(orderId));
        if (dialog.printed()) {
            notifier.success("print.printed");
        } else if (dialog.workshopWanted()) {
            navigator.switchTo(WorkshopView.class);
        }
    }
}

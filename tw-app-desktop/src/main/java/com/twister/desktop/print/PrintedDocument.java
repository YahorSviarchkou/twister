package com.twister.desktop.print;

import com.twister.domain.order.OrderNumber;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.print.IntakeDocuments;
import com.twister.workflow.print.WorkReceipt;
import java.util.List;
import java.util.function.Consumer;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.layout.Region;

/** What the preview shows and a printer prints about one order, whichever document it is. */
public interface PrintedDocument {

    OrderNumber number();

    /** {@code null} until the owner fills in the workshop's details. */
    WorkshopDetails workshop();

    /** The workshop's setting, which the person printing may change for one print. */
    PaperFormat paperFormat();

    /** Whether it shows amounts while the owner has chosen no currency to name with them. */
    boolean currencyMissing();

    /** Lays the pages out; see {@link DocumentPages#build}. */
    List<Region> pages(FxMessages messages, PaperFormat format, double width, double height, Consumer<Region> place);

    /** Pages for the printer, each in a scene of its own. */
    default List<Region> pages(FxMessages messages, PaperFormat format, double width, double height) {
        return pages(messages, format, width, height, page -> new Scene(new Group(page)));
    }

    /** The intake receipt and the order tag. */
    record Intake(IntakeDocuments content) implements PrintedDocument {

        @Override
        public OrderNumber number() {
            return content.number();
        }

        @Override
        public WorkshopDetails workshop() {
            return content.workshop();
        }

        @Override
        public PaperFormat paperFormat() {
            return content.paperFormat();
        }

        @Override
        public boolean currencyMissing() {
            return false;
        }

        @Override
        public List<Region> pages(
                FxMessages messages, PaperFormat format, double width, double height, Consumer<Region> place) {
            return new IntakePages(messages).build(content, format, width, height, place);
        }
    }

    /** The receipt of the completed work. */
    record Work(WorkReceipt content) implements PrintedDocument {

        @Override
        public OrderNumber number() {
            return content.number();
        }

        @Override
        public WorkshopDetails workshop() {
            return content.workshop();
        }

        @Override
        public PaperFormat paperFormat() {
            return content.paperFormat();
        }

        @Override
        public boolean currencyMissing() {
            return content.currency() == null;
        }

        @Override
        public List<Region> pages(
                FxMessages messages, PaperFormat format, double width, double height, Consumer<Region> place) {
            return new WorkReceiptPages(messages).build(content, format, width, height, place);
        }
    }
}

package com.twister.desktop.print;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderId;
import com.twister.domain.workshop.PaperFormat;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.print.ShowIntakeDocuments;
import com.twister.workflow.print.ShowIntakeDocumentsHandler;
import com.twister.workflow.print.ShowWorkReceipt;
import com.twister.workflow.print.ShowWorkReceiptHandler;
import com.twister.workflow.shared.CurrentActor;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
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
 * The preview of the documents of an order before they go to a printer, never automatically. The paper
 * starts as the workshop's setting and may be switched for this print; the printer starts as the system's default.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class PrintPreviewViewModel {

    private final ShowIntakeDocumentsHandler showIntake;
    private final ShowWorkReceiptHandler showWork;
    private final Printers printers;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Background background;

    private final ReadOnlyObjectWrapper<PrintedDocument> document = new ReadOnlyObjectWrapper<>();
    private final ObjectProperty<PaperFormat> paperFormat = new SimpleObjectProperty<>(PaperFormat.A4);
    private final ObservableList<String> printerNames = FXCollections.observableArrayList();
    private final ObjectProperty<String> printer = new SimpleObjectProperty<>();
    private final ReadOnlyBooleanWrapper mayOpenWorkshop = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper rollMissing = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper printed = new ReadOnlyBooleanWrapper();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final BooleanBinding workshopMissing;
    private final BooleanBinding currencyMissing;
    private final BooleanBinding canPrint;

    public PrintPreviewViewModel(
            ShowIntakeDocumentsHandler showIntake,
            ShowWorkReceiptHandler showWork,
            Printers printers,
            CurrentActor actor,
            AccessPolicy access,
            Background background) {
        this.showIntake = showIntake;
        this.showWork = showWork;
        this.printers = printers;
        this.actor = actor;
        this.access = access;
        this.background = background;
        workshopMissing = Bindings.createBooleanBinding(
                () -> document.get() != null && document.get().workshop() == null, document);
        currencyMissing = Bindings.createBooleanBinding(
                () -> document.get() != null
                        && document.get().workshop() != null
                        && document.get().currencyMissing(),
                document);
        canPrint = document.isNotNull().and(printer.isNotNull());
        printer.addListener((observable, before, now) -> checkRoll());
        paperFormat.addListener((observable, before, now) -> checkRoll());
    }

    /**
     * Reads the intake receipt and the tag of the order, and the printers of this PC.
     *
     * @param reprint whether the receipt is marked as printed again
     */
    public void prepare(OrderId orderId, boolean reprint) {
        prepare(() -> new PrintedDocument.Intake(showIntake.handle(new ShowIntakeDocuments(orderId, reprint))));
    }

    /** Reads the receipt of the order's completed work and the printers of this PC. */
    public void prepareWorkReceipt(OrderId orderId) {
        prepare(() -> new PrintedDocument.Work(showWork.handle(new ShowWorkReceipt(orderId))));
    }

    private void prepare(Supplier<PrintedDocument> read) {
        background.run(
                () -> new Loaded(
                        read.get(),
                        access.allows(actor.current(), Permission.WORKSHOP_MANAGE),
                        printers.names(),
                        printers.defaultName()),
                this::show,
                refused -> errorKey.set(refused.messageKey()));
    }

    /** Sends the documents to the chosen printer; the dialog closes once they are taken. */
    public void print() {
        if (!canPrint.get()) {
            return;
        }
        errorKey.set(null);
        switch (printers.print(printer.get(), paperFormat.get(), document.get())) {
            case PRINTED -> printed.set(true);
            case FAILED -> errorKey.set("print.failed");
            case TOO_LONG -> errorKey.set("print.tooLong");
        }
    }

    /** The document as read, {@code null} before. */
    public ReadOnlyObjectProperty<PrintedDocument> documentProperty() {
        return document.getReadOnlyProperty();
    }

    /** The paper of this print, the workshop's setting until switched. */
    public ObjectProperty<PaperFormat> paperFormatProperty() {
        return paperFormat;
    }

    public ObservableList<String> printerNames() {
        return printerNames;
    }

    /** The chosen printer, {@code null} when this PC has none. */
    public ObjectProperty<String> printerProperty() {
        return printer;
    }

    /** True when the owner has not filled in the workshop's details: the documents print without a header. */
    public BooleanBinding workshopMissingProperty() {
        return workshopMissing;
    }

    /** True when the amounts print without a currency, as the owner has chosen none. */
    public BooleanBinding currencyMissingProperty() {
        return currencyMissing;
    }

    /** Whether the person may fill the details in themselves, on the workshop screen. */
    public ReadOnlyBooleanProperty mayOpenWorkshopProperty() {
        return mayOpenWorkshop.getReadOnlyProperty();
    }

    /** True when a roll is chosen but the printer offers none: the slips go on its usual paper. */
    public ReadOnlyBooleanProperty rollMissingProperty() {
        return rollMissing.getReadOnlyProperty();
    }

    public BooleanBinding canPrintProperty() {
        return canPrint;
    }

    /** Becomes true once the printer took the documents. */
    public ReadOnlyBooleanProperty printedProperty() {
        return printed.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    private void show(Loaded loaded) {
        errorKey.set(null);
        mayOpenWorkshop.set(loaded.mayOpenWorkshop());
        printerNames.setAll(loaded.printers());
        paperFormat.set(loaded.document().paperFormat());
        printer.set(loaded.defaultPrinter()
                .filter(loaded.printers()::contains)
                .orElse(loaded.printers().isEmpty() ? null : loaded.printers().getFirst()));
        document.set(loaded.document());
    }

    private void checkRoll() {
        rollMissing.set(paperFormat.get() == PaperFormat.ROLL_80
                && printer.get() != null
                && !printers.offersRoll(printer.get()));
    }

    private record Loaded(
            PrintedDocument document,
            boolean mayOpenWorkshop,
            List<String> printers,
            Optional<String> defaultPrinter) {}
}

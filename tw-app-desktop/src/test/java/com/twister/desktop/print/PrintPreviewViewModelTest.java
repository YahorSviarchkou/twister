package com.twister.desktop.print;

import static com.twister.workflow.order.support.SwitchableActor.FRONT_DESK;
import static com.twister.workflow.order.support.SwitchableActor.MECHANIC;
import static com.twister.workflow.order.support.SwitchableActor.OWNER;
import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.shared.Money;
import com.twister.domain.workshop.PaperFormat;
import com.twister.workflow.order.CloseWithoutRepair;
import com.twister.workflow.order.RecordDiagnosis;
import com.twister.workflow.order.StartDiagnosis;
import com.twister.workflow.print.PrintTestWorkflow;
import com.twister.workflow.workshop.ChangeWorkshop;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PrintPreviewViewModelTest {

    private final PrintTestWorkflow workflow = new PrintTestWorkflow();
    private final FakePrinters printers = new FakePrinters();
    private final PrintPreviewViewModel model = new PrintPreviewViewModel(
            workflow.documents,
            workflow.workReceipt,
            printers,
            workflow.intake.orders.session,
            workflow.intake.orders.access,
            new DirectBackground());
    private OrderId order;

    @BeforeEach
    void anOrderIsAccepted() {
        workflow.intake.orders.session.switchTo(FRONT_DESK);
        CustomerId anna = workflow.intake.customer("Petrova", "Anna", "+375291234567");
        order = workflow.intake.order(anna, workflow.intake.vehicle(anna, "Blue Merida"), "Brakes squeal");
    }

    @Test
    void thePreviewStartsWithTheWorkshopsPaperAndTheDefaultPrinter() {
        setUpWorkshop(PaperFormat.ROLL_80);
        printers.roll.add("Xprinter XP-80C");

        model.prepare(order, false);

        assertThat(model.documentProperty().get().number()).isEqualTo(new OrderNumber(2026, 1));
        assertThat(model.paperFormatProperty().get()).isEqualTo(PaperFormat.ROLL_80);
        assertThat(model.printerNames()).containsExactly("HP LaserJet", "Xprinter XP-80C");
        assertThat(model.printerProperty().get()).isEqualTo("Xprinter XP-80C");
        assertThat(model.workshopMissingProperty().get()).isFalse();
        assertThat(model.rollMissingProperty().get()).isFalse();
        assertThat(model.canPrintProperty().get()).isTrue();
    }

    @Test
    void aRollOnAnOfficePrinterIsWarnedAboutAndTheDeskMaySwitchToA4ForThisPrint() {
        setUpWorkshop(PaperFormat.ROLL_80);
        model.prepare(order, false);

        model.printerProperty().set("HP LaserJet");
        assertThat(model.rollMissingProperty().get()).isTrue();

        model.paperFormatProperty().set(PaperFormat.A4);
        assertThat(model.rollMissingProperty().get()).isFalse();

        model.print();

        assertThat(printers.jobs).containsExactly(new Job("HP LaserJet", PaperFormat.A4, new OrderNumber(2026, 1)));
        assertThat(model.printedProperty().get()).isTrue();
        // One print only: the workshop keeps its paper.
        assertThat(workflow.workshop.settings.load().paperFormat()).isEqualTo(PaperFormat.ROLL_80);
    }

    @Test
    void beforeTheWorkshopIsSetUpTheDeskIsWarnedAndOnlyTheOwnerIsSentToFillItIn() {
        model.prepare(order, false);

        assertThat(model.workshopMissingProperty().get()).isTrue();
        assertThat(model.mayOpenWorkshopProperty().get()).isFalse();
        assertThat(model.paperFormatProperty().get()).isEqualTo(PaperFormat.A4);
        assertThat(model.canPrintProperty().get()).isTrue();

        workflow.intake.orders.session.switchTo(OWNER);
        var ownersPreview = new PrintPreviewViewModel(
                workflow.documents,
                workflow.workReceipt,
                printers,
                workflow.intake.orders.session,
                workflow.intake.orders.access,
                new DirectBackground());
        ownersPreview.prepare(order, false);

        assertThat(ownersPreview.workshopMissingProperty().get()).isTrue();
        assertThat(ownersPreview.mayOpenWorkshopProperty().get()).isTrue();
    }

    @Test
    void aMechanicReprintsOnTheFirstPrinterWhenThereIsNoDefault() {
        printers.defaultPrinter = null;
        workflow.intake.orders.session.switchTo(MECHANIC);

        model.prepare(order, true);
        assertThat(((PrintedDocument.Intake) model.documentProperty().get())
                        .content()
                        .reprintedAt())
                .isNotNull();
        model.print();

        assertThat(printers.jobs).containsExactly(new Job("HP LaserJet", PaperFormat.A4, new OrderNumber(2026, 1)));
    }

    @Test
    void aPrinterThatRefusesTheJobKeepsThePreviewOpenWithAMessage() {
        printers.refusal = Printers.Outcome.FAILED;
        model.prepare(order, false);

        model.print();

        assertThat(model.printedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("print.failed");

        printers.refusal = Printers.Outcome.TOO_LONG;
        model.print();
        assertThat(model.printedProperty().get()).isFalse();
        assertThat(model.errorKeyProperty().get()).isEqualTo("print.tooLong");
    }

    @Test
    void withoutPrintersOrDocumentsNothingIsPrinted() {
        printers.names.clear();
        printers.defaultPrinter = null;
        model.prepare(order, false);

        assertThat(model.printerProperty().get()).isNull();
        assertThat(model.canPrintProperty().get()).isFalse();
        model.print();
        assertThat(printers.jobs).isEmpty();

        var lost = new PrintPreviewViewModel(
                workflow.documents,
                workflow.workReceipt,
                printers,
                workflow.intake.orders.session,
                workflow.intake.orders.access,
                new DirectBackground());
        lost.prepare(new OrderId(UUID.randomUUID()), false);

        assertThat(lost.documentProperty().get()).isNull();
        assertThat(lost.errorKeyProperty().get()).isEqualTo("order.notFound");
    }

    @Test
    void theWorkReceiptIsPrintedOnceTheOrderIsReadyAndWarnsWithoutACurrency() {
        setUpWorkshop(PaperFormat.A4);
        model.prepareWorkReceipt(order);
        assertThat(model.documentProperty().get()).isNull();
        assertThat(model.errorKeyProperty().get()).isEqualTo("print.work.notFinished");

        var orders = workflow.intake.orders;
        orders.session.switchTo(OWNER);
        orders.startDiagnosis.handle(new StartDiagnosis(order));
        orders.recordDiagnosis.handle(new RecordDiagnosis(order, 0, "Nothing to repair", new Money(500)));
        orders.closeWithoutRepair.handle(new CloseWithoutRepair(order));
        model.prepareWorkReceipt(order);

        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.documentProperty().get()).isInstanceOf(PrintedDocument.Work.class);
        assertThat(model.workshopMissingProperty().get()).isFalse();
        assertThat(model.currencyMissingProperty().get()).isTrue();
        model.print();
        assertThat(printers.jobs).containsExactly(new Job("Xprinter XP-80C", PaperFormat.A4, new OrderNumber(2026, 1)));

        // The intake receipt shows no amounts.
        model.prepare(order, true);
        assertThat(model.currencyMissingProperty().get()).isFalse();
    }

    private void setUpWorkshop(PaperFormat format) {
        workflow.intake.orders.session.switchTo(OWNER);
        workflow.workshop.change.handle(
                new ChangeWorkshop("Spitsa", null, null, null, null, null, "Storage 30 days.", null, format, null, 0));
        workflow.intake.orders.session.switchTo(FRONT_DESK);
    }

    private record Job(String printer, PaperFormat format, OrderNumber number) {}

    private static final class FakePrinters implements Printers {

        final List<String> names = new ArrayList<>(List.of("Xprinter XP-80C", "HP LaserJet"));
        final Set<String> roll = new HashSet<>();
        final List<Job> jobs = new ArrayList<>();
        String defaultPrinter = "Xprinter XP-80C";
        Outcome refusal;

        @Override
        public List<String> names() {
            return names.stream().sorted().toList();
        }

        @Override
        public Optional<String> defaultName() {
            return Optional.ofNullable(defaultPrinter);
        }

        @Override
        public boolean offersRoll(String printer) {
            return roll.contains(printer);
        }

        @Override
        public Outcome print(String printer, PaperFormat format, PrintedDocument document) {
            if (refusal != null) {
                return refusal;
            }
            jobs.add(new Job(printer, format, document.number()));
            return Outcome.PRINTED;
        }
    }
}

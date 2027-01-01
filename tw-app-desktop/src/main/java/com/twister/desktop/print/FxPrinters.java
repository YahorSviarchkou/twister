package com.twister.desktop.print;

import com.twister.domain.workshop.PaperFormat;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.print.IntakeDocuments;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javafx.print.PageLayout;
import javafx.print.PageOrientation;
import javafx.print.Paper;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.layout.Region;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Prints through JavaFX's {@link PrinterJob}: A4 portrait with the driver's default margins, or the driver's 80 mm
 * roll with its smallest margins. A printer without a roll gets the slips at the top left of its default paper,
 * which the preview warns about. Call {@link #print} on the FX thread.
 */
@Component
class FxPrinters implements Printers {

    private static final Logger log = LoggerFactory.getLogger(FxPrinters.class);

    private final FxMessages messages;

    FxPrinters(FxMessages messages) {
        this.messages = messages;
    }

    @Override
    public List<String> names() {
        return Printer.getAllPrinters().stream()
                .map(Printer::getName)
                .sorted(Comparator.naturalOrder())
                .toList();
    }

    @Override
    public Optional<String> defaultName() {
        return Optional.ofNullable(Printer.getDefaultPrinter()).map(Printer::getName);
    }

    @Override
    public boolean offersRoll(String printer) {
        return find(printer).flatMap(FxPrinters::roll).isPresent();
    }

    @Override
    public Outcome print(String name, PaperFormat format, IntakeDocuments documents) {
        Optional<Printer> printer = find(name);
        if (printer.isEmpty()) {
            log.warn("The printer {} is gone", name);
            return Outcome.FAILED;
        }
        PageLayout layout = layout(printer.get(), format);
        List<Region> pages = new IntakePages(messages)
                .build(documents, format, layout.getPrintableWidth(), layout.getPrintableHeight());
        if (pages.stream().anyMatch(page -> isCut(page.getBoundsInParent().getHeight(), layout.getPrintableHeight()))) {
            log.warn("The paper of the printer {} is too short for order {}", name, documents.number());
            return Outcome.TOO_LONG;
        }
        PrinterJob job = PrinterJob.createPrinterJob(printer.get());
        if (job == null) {
            log.warn("The printer {} refused a new job", name);
            return Outcome.FAILED;
        }
        job.getJobSettings()
                .setJobName(messages.get("print.jobName", documents.number().toString()));
        job.getJobSettings().setPageLayout(layout);
        for (Region page : pages) {
            if (!job.printPage(layout, page)) {
                log.warn(
                        "The printer {} failed on a page of order {}: {}",
                        name,
                        documents.number(),
                        job.getJobStatus());
                job.cancelJob();
                return Outcome.FAILED;
            }
        }
        return job.endJob() ? Outcome.PRINTED : Outcome.FAILED;
    }

    /** Whether a page of this height loses its end on paper this high; rounding of a fitted page does not count. */
    static boolean isCut(double page, double paper) {
        return page > paper + 1;
    }

    private static PageLayout layout(Printer printer, PaperFormat format) {
        return switch (format) {
            case A4 -> printer.createPageLayout(Paper.A4, PageOrientation.PORTRAIT, Printer.MarginType.DEFAULT);
            case ROLL_80 ->
                printer.createPageLayout(
                        roll(printer).orElse(printer.getDefaultPageLayout().getPaper()),
                        PageOrientation.PORTRAIT,
                        Printer.MarginType.HARDWARE_MINIMUM);
        };
    }

    private static Optional<Paper> roll(Printer printer) {
        return RollPaper.among(printer.getPrinterAttributes().getSupportedPapers(), Paper::getWidth, Paper::getHeight);
    }

    private static Optional<Printer> find(String name) {
        return Printer.getAllPrinters().stream()
                .filter(printer -> printer.getName().equals(name))
                .findFirst();
    }
}

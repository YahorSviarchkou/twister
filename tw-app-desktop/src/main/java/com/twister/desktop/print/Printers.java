package com.twister.desktop.print;

import com.twister.domain.workshop.PaperFormat;
import com.twister.workflow.print.IntakeDocuments;
import java.util.List;
import java.util.Optional;

/**
 * The printers of this PC by name, and printing the intake documents on one of them. An interface so that the preview
 * can be tested without printers.
 */
public interface Printers {

    /** The names of the installed printers, sorted. */
    List<String> names();

    /** The printer the system prints on unless told otherwise, if there is one. */
    Optional<String> defaultName();

    /** Whether the printer's driver offers an 80 mm roll; without one the slips print on its usual paper. */
    boolean offersRoll(String printer);

    /**
     * Sends the documents to the printer as one job.
     *
     * @return what became of it; nothing is printed unless it is {@link Outcome#PRINTED}
     */
    Outcome print(String printer, PaperFormat format, IntakeDocuments documents);

    enum Outcome {
        PRINTED,
        /** The printer is gone or did not take the job. */
        FAILED,
        /** A slip is longer than the roll the driver offers: its end, where the signatures are, would be cut off. */
        TOO_LONG
    }
}

package com.twister.domain.order;

import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Texts;

/**
 * Checks the texts staff type into an order when they are entered. The limits are for a page pasted by mistake; an order
 * stored with a longer text still opens, so the order's own parts do not check them.
 */
public final class OrderTexts {

    /** The complaint is printed on the receipts next to the {@link IntakeNotes}, so it gets as much room as they do. */
    public static final int COMPLAINT_MAX = IntakeNotes.MAX_LENGTH;

    public static final int COMPLAINT_LINES_MAX = IntakeNotes.MAX_LINES;

    public static final int FINDINGS_MAX = 4_000;
    public static final int REASON_MAX = 500;
    /** Room for the full name of the customer, which the form suggests. */
    public static final int APPROVED_BY_MAX = 250;

    private OrderTexts() {}

    /**
     * @return the complaint without surrounding blanks, possibly empty
     * @throws DomainException {@code order.complaint.missing} for {@code null}, {@code order.complaint.tooLong} for too
     *     many characters or lines
     */
    static String complaint(String text) {
        if (text == null) {
            throw new DomainException("order.complaint.missing");
        }
        String complaint = Texts.limited(text, COMPLAINT_MAX, "order.complaint.tooLong");
        if (complaint == null) {
            return "";
        }
        if (complaint.lines().count() > COMPLAINT_LINES_MAX) {
            throw new DomainException("order.complaint.tooLong", COMPLAINT_LINES_MAX);
        }
        return complaint;
    }

    /** @throws DomainException {@code order.diagnosis.tooLong} */
    static void checkFindings(String text) {
        Texts.limited(text, FINDINGS_MAX, "order.diagnosis.tooLong");
    }

    /** @throws DomainException {@code order.approval.approvedBy.tooLong} */
    static void checkApprovedBy(String text) {
        Texts.limited(text, APPROVED_BY_MAX, "order.approval.approvedBy.tooLong");
    }

    /**
     * Why somebody took a step, for the history.
     *
     * @return {@code null} if nothing is given
     * @throws DomainException {@code order.reason.tooLong}
     */
    public static String reason(String text) {
        return Texts.limited(text, REASON_MAX, "order.reason.tooLong");
    }

    /** As {@link #reason(String)}, for a step that needs one: a blank text is refused with this key. */
    static String requiredReason(String text, String missingKey) {
        String reason = reason(text);
        if (reason == null) {
            throw new DomainException(missingKey);
        }
        return reason;
    }
}

package com.twister.domain.order;

import com.twister.domain.shared.DomainException;
import java.util.List;

/**
 * What the front desk noted about the vehicle when it came in. The customer signs the receipt with these notes, so
 * they do not change afterwards. Blank notes become {@code null}, blank lines are dropped, and the length is limited in
 * characters and lines so that the receipt stays readable.
 *
 * @param condition scratches, missing or broken parts; {@code null} if nothing was noted
 * @param itemsLeft what stays with the vehicle, such as a charger, a key or a lock; {@code null} if nothing was noted
 */
public record IntakeNotes(String condition, String itemsLeft) {

    public static final int MAX_LENGTH = 500;
    public static final int MAX_LINES = 10;

    /** Nothing was noted. */
    public static final IntakeNotes NONE = new IntakeNotes(null, null);

    public IntakeNotes {
        condition = clean(condition, "order.intake.condition.tooLong");
        itemsLeft = clean(itemsLeft, "order.intake.itemsLeft.tooLong");
    }

    private static String clean(String text, String tooLong) {
        if (text == null || text.isBlank()) {
            return null;
        }
        List<String> lines =
                text.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
        String cleaned = String.join("\n", lines);
        if (cleaned.length() > MAX_LENGTH || lines.size() > MAX_LINES) {
            throw new DomainException(tooLong, MAX_LENGTH, MAX_LINES);
        }
        return cleaned;
    }
}

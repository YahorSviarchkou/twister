package com.twister.domain.order;

import com.twister.domain.shared.DomainException;

/**
 * What the front desk noted about the vehicle when it came in. The customer signs the receipt with these notes, so
 * they do not change afterwards. Blank notes become {@code null}.
 *
 * @param condition scratches, missing or broken parts; {@code null} if nothing was noted
 * @param itemsLeft what stays with the vehicle, such as a charger, a key or a lock; {@code null} if nothing was noted
 */
public record IntakeNotes(String condition, String itemsLeft) {

    public static final int MAX_LENGTH = 500;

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
        String stripped = text.strip();
        if (stripped.length() > MAX_LENGTH) {
            throw new DomainException(tooLong, MAX_LENGTH);
        }
        return stripped;
    }
}

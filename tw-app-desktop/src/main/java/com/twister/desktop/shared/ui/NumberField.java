package com.twister.desktop.shared.ui;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.control.TextField;

/**
 * A field for one amount or count. A text field drops tabs and line breaks from pasted text, which makes one wrong
 * number of two spreadsheet cells: {@code 2} and {@code 12.50} become {@code 212.50}. This one takes the single cell,
 * with the line break a spreadsheet adds after it, and refuses several.
 */
public class NumberField extends TextField {

    private StringProperty errorKey = new SimpleStringProperty();
    private String refusedKey;

    /**
     * Shows a refused paste as this message key among the errors of the form; the next text the field takes clears it.
     */
    public void reportTo(StringProperty errorKey, String refusedKey) {
        this.errorKey = errorKey;
        this.refusedKey = refusedKey;
    }

    // Typing and every kind of paste end here, before the text field cleans the text.
    @Override
    public void replaceText(int start, int end, String text) {
        String pasted = text == null ? "" : text;
        String value = pasted.replaceFirst("(\\r\\n|[\\t\\r\\n])$", "");
        // Empty cells are refused too: they would silently wipe the amount that is there.
        if (value.chars().anyMatch(NumberField::separatesCells) || value.isEmpty() && !pasted.isEmpty()) {
            errorKey.set(refusedKey);
            return;
        }
        super.replaceText(start, end, value);
        if (refusedKey != null && refusedKey.equals(errorKey.get())) {
            errorKey.set(null);
        }
    }

    private static boolean separatesCells(int character) {
        return character < ' ' || character == '\u0085' || character == '\u2028' || character == '\u2029';
    }
}

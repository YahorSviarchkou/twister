package com.twister.desktop.shared.ui;

import javafx.scene.control.TextField;

/**
 * A field for one amount or count. A text field drops tabs and line breaks from pasted text, which makes one wrong
 * number of two spreadsheet cells: {@code 2} and {@code 12.50} become {@code 212.50}. This one takes the single cell,
 * with the line break a spreadsheet adds after it, and refuses several.
 */
public class NumberField extends TextField {

    private Runnable onSeveralValues = () -> {};

    /** Called when a paste was refused because it holds more than one value. */
    public void setOnSeveralValues(Runnable action) {
        onSeveralValues = action;
    }

    // Typing and every kind of paste end here, before the text field cleans the text.
    @Override
    public void replaceText(int start, int end, String text) {
        String value = text == null ? "" : text.replaceFirst("[\\t\\r\\n\\x0B\\f]+$", "");
        if (value.chars().anyMatch(NumberField::separatesCells)) {
            onSeveralValues.run();
            return;
        }
        super.replaceText(start, end, value);
    }

    private static boolean separatesCells(int character) {
        return character < ' ' || character == '\u0085' || character == '\u2028' || character == '\u2029';
    }
}

package com.twister.desktop.shared.ui;

import javafx.beans.InvalidationListener;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;

/**
 * A text area as high as its text, wrapped lines included: at least {@code minRowCount} rows, at most {@code
 * maxRowCount}, then it scrolls. Layouts cannot squeeze it below that height. In FXML: {@code <GrowingTextArea
 * minRowCount="3" maxRowCount="10" wrapText="true"/>}; it ignores {@code prefRowCount} and sets {@code minHeight}
 * itself. With equal counts it keeps that many rows whatever the text, as a plain text area with {@code prefRowCount}
 * would if layouts could not squeeze it.
 */
public class GrowingTextArea extends TextArea {

    // Lays the text out as the skin's text node does, to count the rows it takes.
    private final Text probe = new Text();
    private final InvalidationListener fit = observable -> fit();
    private int minRowCount = 1;
    private int maxRowCount = DEFAULT_PREF_ROW_COUNT;
    private int rows;
    private double rowHeight;
    // The skin's parts, as the TextArea CSS reference names them: the scroll pane and its content region.
    private ScrollPane pane;
    private Region content;

    public GrowingTextArea() {
        // The skin's minimum is one line, down to which a VBox short of height squeezes its children. Bound, as a
        // stylesheet would override a value set in code.
        minHeightProperty().bind(new SimpleDoubleProperty(USE_PREF_SIZE));
        textProperty().addListener(fit);
        fontProperty().addListener(fit);
        wrapTextProperty().addListener(fit);
        skinProperty().addListener(observable -> watchContent());
        fit();
    }

    public int getMinRowCount() {
        return minRowCount;
    }

    public void setMinRowCount(int minRowCount) {
        this.minRowCount = minRowCount;
        fit();
    }

    public int getMaxRowCount() {
        return maxRowCount;
    }

    public void setMaxRowCount(int maxRowCount) {
        this.maxRowCount = maxRowCount;
        fit();
    }

    // Not the skin's height from prefRowCount: the skin measures its line once, before the stylesheet styles the
    // text, and comes out a few pixels short per line.
    @Override
    protected double computePrefHeight(double width) {
        if (content == null) {
            return super.computePrefHeight(width);
        }
        return snapSizeY(snappedTopInset()
                + pane.snappedTopInset()
                + content.snappedTopInset()
                + rows * rowHeight
                + content.snappedBottomInset()
                + pane.snappedBottomInset()
                + snappedBottomInset());
    }

    // The width the text wraps at is the content region's less its padding; it is known only after a layout.
    private void watchContent() {
        if (content != null) {
            content.widthProperty().removeListener(fit);
        }
        pane = lookup(".scroll-pane") instanceof ScrollPane found ? found : null;
        content = pane != null && pane.getContent() instanceof Region region ? region : null;
        if (content != null) {
            content.widthProperty().addListener(fit);
        }
        fit();
    }

    private void fit() {
        probe.setFont(getFont());
        // The themes give the skin's text a taller line than a plain Text node has (-fx-bounds-type).
        if (content != null && content.lookup(".text") instanceof Text text) {
            probe.setBoundsType(text.getBoundsType());
        }
        probe.setWrappingWidth(0);
        probe.setText("");
        double newRowHeight = probe.getLayoutBounds().getHeight();
        probe.setWrappingWidth(isWrapText() ? wrappingWidth() : 0);
        probe.setText(getText() == null ? "" : getText());
        long textRows = Math.round(probe.getLayoutBounds().getHeight() / newRowHeight);
        int newRows = Math.clamp(textRows, minRowCount, Math.max(minRowCount, maxRowCount));
        if (newRows != rows || newRowHeight != rowHeight) {
            rows = newRows;
            rowHeight = newRowHeight;
            requestLayout();
        }
    }

    private double wrappingWidth() {
        if (content == null) {
            return 0;
        }
        return Math.max(content.getWidth() - content.snappedLeftInset() - content.snappedRightInset(), 0);
    }
}

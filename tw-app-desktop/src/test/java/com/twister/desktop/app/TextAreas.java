package com.twister.desktop.app;

import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Region;

/** Measures what a laid-out text area shows of its text. */
final class TextAreas {

    private TextAreas() {}

    /**
     * How much of the text is out of sight, in pixels; read from the text node, as the skin settles the size of its
     * content region only on the next pulse.
     */
    static double hiddenText(TextArea area) {
        var pane = (ScrollPane) area.lookup(".scroll-pane");
        var content = (Region) pane.getContent();
        return content.lookup(".text").getLayoutBounds().getHeight()
                + content.snappedTopInset()
                + content.snappedBottomInset()
                - pane.getViewportBounds().getHeight();
    }
}

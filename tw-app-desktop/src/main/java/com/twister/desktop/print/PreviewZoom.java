package com.twister.desktop.print;

import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.SimpleObjectProperty;

/**
 * How large the preview shows the paper: fitted to the window, which then follows its size, or a fixed step. At 100 %
 * the paper has its real size on a 96 dpi screen.
 */
final class PreviewZoom {

    enum Fit {
        WIDTH,
        WHOLE_PAGE
    }

    private static final double PIXELS_PER_POINT = 96.0 / 72;
    private static final int[] STEPS = {25, 50, 75, 100, 125, 150, 200, 300};
    // A roll is narrow: filling the window with it would show a few huge lines.
    private static final int WIDEST_FIT = 150;

    private final ObjectProperty<Fit> fit = new SimpleObjectProperty<>(Fit.WIDTH);
    private final ReadOnlyDoubleWrapper percent = new ReadOnlyDoubleWrapper(100);
    private double paperWidth;
    private double paperHeight;
    private double spaceWidth;
    private double spaceHeight;

    PreviewZoom() {
        fit.addListener((observable, before, now) -> refit());
    }

    /** What the paper is fitted to, {@code null} after a step in or out. */
    ObjectProperty<Fit> fitProperty() {
        return fit;
    }

    ReadOnlyDoubleProperty percentProperty() {
        return percent.getReadOnlyProperty();
    }

    /** Screen pixels for one point of paper. */
    double scale() {
        return percent.get() / 100 * PIXELS_PER_POINT;
    }

    /** The widest and the tallest sheet, in points. */
    void setPaper(double width, double height) {
        paperWidth = width;
        paperHeight = height;
        refit();
    }

    /** The room the window leaves for a sheet, in pixels. */
    void setSpace(double width, double height) {
        spaceWidth = width;
        spaceHeight = height;
        refit();
    }

    void in() {
        for (int step : STEPS) {
            if (step > percent.get() + 0.5) {
                fix(step);
                return;
            }
        }
    }

    void out() {
        for (int i = STEPS.length - 1; i >= 0; i--) {
            if (STEPS[i] < percent.get() - 0.5) {
                fix(STEPS[i]);
                return;
            }
        }
    }

    private void fix(int step) {
        fit.set(null);
        percent.set(step);
    }

    private void refit() {
        if (fit.get() == null || paperWidth <= 0 || paperHeight <= 0 || spaceWidth <= 0 || spaceHeight <= 0) {
            return;
        }
        double fitted = spaceWidth / paperWidth;
        if (fit.get() == Fit.WHOLE_PAGE) {
            fitted = Math.min(fitted, spaceHeight / paperHeight);
        }
        // Whole percents, rounded down, so that a fitted page never asks for a scroll bar.
        double whole = Math.floor(fitted / PIXELS_PER_POINT * 100);
        percent.set(Math.clamp(whole, 10, WIDEST_FIT));
    }
}

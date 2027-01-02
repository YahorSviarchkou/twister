package com.twister.desktop.print;

import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.ToDoubleFunction;

/**
 * Finds the 80 mm roll among the papers a printer's driver offers. JavaFX cannot define a paper size of its own, so a
 * receipt printer is usable only through a size its driver names, such as "80 x 297 mm" or "Roll paper 80 x 3276 mm".
 */
final class RollPaper {

    // Drivers name the roll by its width (80 mm, sometimes 79.5) or by what they print on it (72 mm).
    private static final double NARROWEST = 70 * DocumentPages.POINTS_PER_MM;
    private static final double WIDEST = 82 * DocumentPages.POINTS_PER_MM;

    private RollPaper() {}

    /**
     * The roll among the papers, the longest when there are several, so that long terms are not cut off.
     *
     * @param width and {@code height} of a paper in points
     */
    static <P> Optional<P> among(Collection<P> papers, ToDoubleFunction<P> width, ToDoubleFunction<P> height) {
        return papers.stream()
                .filter(paper -> width.applyAsDouble(paper) >= NARROWEST && width.applyAsDouble(paper) <= WIDEST)
                .max(Comparator.comparingDouble(height));
    }
}

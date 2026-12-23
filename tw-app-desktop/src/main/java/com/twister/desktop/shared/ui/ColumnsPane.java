package com.twister.desktop.shared.ui;

import java.util.List;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

/**
 * Lays its children out in columns of one width that fill the pane: as many as fit without a child narrower than its
 * minimum width, over rows as even as possible, so eight children wrap to 4 + 4 rather than 5 + 3. The children of a
 * row share its height, which follows texts that wrap.
 */
public class ColumnsPane extends Pane {

    private static final double GAP = 12;

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computeMinWidth(double height) {
        return snappedLeftInset() + widestMinimum() + snappedRightInset();
    }

    @Override
    protected double computePrefWidth(double height) {
        int children = getManagedChildren().size();
        return snappedLeftInset() + children * widestMinimum() + Math.max(0, children - 1) * GAP + snappedRightInset();
    }

    @Override
    protected double computeMinHeight(double width) {
        return computePrefHeight(width);
    }

    @Override
    protected double computePrefHeight(double width) {
        List<Node> children = getManagedChildren();
        double available = width < 0 ? prefWidth(-1) : width;
        int columns = columns(children.size(), available);
        double column = columnWidth(columns, available);
        double height = 0;
        for (int first = 0; first < children.size(); first += columns) {
            height += rowHeight(children, first, columns, column) + (first == 0 ? 0 : GAP);
        }
        return snappedTopInset() + height + snappedBottomInset();
    }

    @Override
    protected void layoutChildren() {
        List<Node> children = getManagedChildren();
        int columns = columns(children.size(), getWidth());
        double column = columnWidth(columns, getWidth());
        double y = snappedTopInset();
        for (int first = 0; first < children.size(); first += columns) {
            double height = rowHeight(children, first, columns, column);
            for (int i = first; i < Math.min(first + columns, children.size()); i++) {
                // Each edge is snapped by itself, so that the last column ends at the edge of the pane.
                double left = snapPositionX(snappedLeftInset() + (i - first) * (column + GAP));
                double right = snapPositionX(snappedLeftInset() + (i - first) * (column + GAP) + column);
                children.get(i).resizeRelocate(left, y, right - left, height);
            }
            y += height + GAP;
        }
    }

    private int columns(int children, double width) {
        if (children == 0) {
            return 1;
        }
        double inner = width - snappedLeftInset() - snappedRightInset();
        int fitting = Math.clamp((long) ((inner + GAP) / (widestMinimum() + GAP)), 1, children);
        int rows = Math.ceilDiv(children, fitting);
        return Math.ceilDiv(children, rows);
    }

    private double columnWidth(int columns, double width) {
        double inner = width - snappedLeftInset() - snappedRightInset();
        return Math.max(0, (inner - (columns - 1) * GAP) / columns);
    }

    private double widestMinimum() {
        return getManagedChildren().stream()
                .mapToDouble(child -> Math.ceil(child.minWidth(-1)))
                .max()
                .orElse(0);
    }

    private double rowHeight(List<Node> children, int first, int columns, double column) {
        return children.subList(first, Math.min(first + columns, children.size())).stream()
                .mapToDouble(child -> snapSizeY(child.prefHeight(Math.floor(column))))
                .max()
                .orElse(0);
    }
}

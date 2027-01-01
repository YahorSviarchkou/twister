package com.twister.desktop.shared.ui;

import com.twister.domain.shared.Money;
import java.text.NumberFormat;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

/** Table columns that hold numbers and show them as text, so that they sort by size and not by their digits. */
public final class NumberColumns {

    private NumberColumns() {}

    /** An amount column; a row without an amount is empty and sorts before zero. */
    public static <S> void money(TableColumn<S, Money> column, Function<S, Money> amount, Locale locale) {
        show(column, amount, value -> MoneyFormat.format(value, locale));
        column.setComparator(Comparator.nullsFirst(Comparator.comparingLong(Money::minor)));
        column.getStyleClass().addAll("tw-num", "tw-money");
    }

    public static <S> void count(TableColumn<S, Integer> column, Function<S, Integer> count, Locale locale) {
        NumberFormat format = NumberFormat.getIntegerInstance(locale);
        show(column, count, format::format);
        column.getStyleClass().addAll("tw-num", "tw-count");
    }

    /** Shows the rows in the order the user chose, also after the list was read again. */
    public static <S> void sortable(TableView<S> table, ObservableList<S> rows) {
        var sorted = new SortedList<>(rows);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
    }

    private static <S, V> void show(TableColumn<S, V> column, Function<S, V> value, Function<V, String> text) {
        column.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(value.apply(row.getValue())));
        column.setCellFactory(shown -> new TableCell<>() {
            @Override
            protected void updateItem(V item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : text.apply(item));
            }
        });
    }
}

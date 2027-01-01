package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.app.FxPlatform;
import com.twister.domain.shared.Money;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NumberFieldTest {

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    // Pasting calls replaceSelection with the text of the clipboard; the clipboard of the PC stays untouched here.
    @ParameterizedTest
    @ValueSource(
            strings = {"2\t12.50", "2\n12.50", "2\r\n12.50\r\n", "\t12.50", "2\u202812.50", "\t\r\n", "\n", "12.50\t\n"
            })
    void severalCellsAreRefusedAndTheFieldKeepsItsText(String pasted) throws Exception {
        onFx(() -> {
            var field = new NumberField();
            var errorKey = new SimpleStringProperty();
            field.reportTo(errorKey, "money.severalValues");
            field.setText("7");
            field.selectAll();

            field.replaceSelection(pasted);

            assertThat(field.getText()).isEqualTo("7");
            assertThat(errorKey.get()).isEqualTo("money.severalValues");

            field.replaceSelection("12.50\n");
            assertThat(field.getText()).isEqualTo("12.50");
            assertThat(errorKey.get()).isNull();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"1 212.50", "1 212.50\n", "1 212.50\r\n", "1 212.50\t"})
    void oneCellReplacesTheSelection(String pasted) throws Exception {
        onFx(() -> {
            var field = new NumberField();
            var errorKey = new SimpleStringProperty("save.refused");
            field.reportTo(errorKey, "money.severalValues");
            field.setText("7");
            field.selectAll();

            field.replaceSelection(pasted);

            assertThat(field.getText()).isEqualTo("1 212.50");
            assertThat(errorKey.get()).isEqualTo("save.refused");
        });
    }

    @Test
    void amountsSortBySizeAndKeepTheOrderWhenTheListIsReadAgain() throws Exception {
        onFx(() -> {
            var rows = FXCollections.observableArrayList(new Money(100_00), new Money(20_00), new Money(3_00));
            var table = new TableView<Money>();
            var column = new TableColumn<Money, Money>("Price");
            NumberColumns.money(column, money -> money.minor() == 0 ? null : money, Locale.ENGLISH);
            table.getColumns().add(column);
            NumberColumns.sortable(table, rows);

            table.getSortOrder().add(column);
            assertThat(table.getItems()).containsExactly(new Money(3_00), new Money(20_00), new Money(100_00));

            rows.setAll(List.of(new Money(1_000_00), new Money(0), new Money(90_00)));
            assertThat(table.getItems()).containsExactly(new Money(0), new Money(90_00), new Money(1_000_00));
        });
    }

    private static void onFx(Runnable check) throws Exception {
        var work = new FutureTask<Void>(check, null);
        Platform.runLater(work);
        work.get(30, TimeUnit.SECONDS);
    }
}

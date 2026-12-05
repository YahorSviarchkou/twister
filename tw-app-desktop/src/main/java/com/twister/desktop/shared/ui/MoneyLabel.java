package com.twister.desktop.shared.ui;

import com.twister.domain.shared.Money;
import java.util.Locale;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.control.Label;

/**
 * An amount in the monospaced digits of {@code tw-num}, so that columns of amounts line up. Formatted by
 * {@link MoneyFormat}; empty while there is no amount.
 */
public class MoneyLabel extends Label {

    private final ObjectProperty<Money> money = new SimpleObjectProperty<>(this, "money");

    public MoneyLabel(Locale locale) {
        getStyleClass().addAll("tw-num", "tw-money");
        textProperty()
                .bind(Bindings.createStringBinding(
                        () -> money.get() == null ? "" : MoneyFormat.format(money.get(), locale), money));
    }

    public ObjectProperty<Money> moneyProperty() {
        return money;
    }

    public Money getMoney() {
        return money.get();
    }

    public void setMoney(Money value) {
        money.set(value);
    }
}

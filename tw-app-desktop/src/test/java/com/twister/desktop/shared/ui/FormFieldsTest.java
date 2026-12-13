package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.app.FxPlatform;
import com.twister.fx.javafx.i18n.FxMessages;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class FormFieldsTest {

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @Test
    void routesFieldErrorsAndClearsOnlyTheFieldBeingEdited() throws Exception {
        var work = new FutureTask<Void>(() -> {
            var name = new TextField();
            var price = new TextField();
            var nameLabel = new Label("Name");
            var priceLabel = new Label("Price");
            var general = new Label();
            var root = new VBox(nameLabel, name, priceLabel, price, general);
            var errorKey = new SimpleStringProperty();
            var bundle = new StaticMessageSource();
            bundle.addMessage("name.taken", Locale.ENGLISH, "Name already taken");
            bundle.addMessage("price.invalid", Locale.ENGLISH, "Enter a valid price");
            bundle.addMessage("save.refused", Locale.ENGLISH, "Could not save");
            var fields = new FormFields(new FxMessages(bundle, Locale.ENGLISH), general, errorKey, key -> switch (key) {
                case "name.taken" -> name;
                case "price.invalid" -> price;
                default -> null;
            });
            fields.field(nameLabel, name);
            fields.field(priceLabel, price);
            var nameError = (Label) root.getChildren().get(2);
            var priceError = (Label) root.getChildren().get(5);
            var danger = PseudoClass.getPseudoClass("danger");

            errorKey.set("name.taken");
            assertThat(nameError.getText()).isEqualTo("Name already taken");
            assertThat(nameError.isManaged()).isTrue();
            assertThat(name.getPseudoClassStates()).contains(danger);
            assertThat(general.isManaged()).isFalse();
            assertThat(priceError.isManaged()).isFalse();

            price.setText("0");
            assertThat(nameError.isManaged()).isTrue();
            name.setText("New name");
            assertThat(nameError.isManaged()).isFalse();
            assertThat(name.getPseudoClassStates()).doesNotContain(danger);
            assertThat(errorKey.get()).isNull();

            errorKey.set("price.invalid");
            assertThat(priceError.getText()).isEqualTo("Enter a valid price");
            assertThat(price.getPseudoClassStates()).contains(danger);
            errorKey.set("save.refused");
            assertThat(priceError.isManaged()).isFalse();
            assertThat(price.getPseudoClassStates()).doesNotContain(danger);
            assertThat(general.getText()).isEqualTo("Could not save");
            assertThat(general.isManaged()).isTrue();
            return null;
        });
        Platform.runLater(work);
        work.get(30, TimeUnit.SECONDS);
    }
}

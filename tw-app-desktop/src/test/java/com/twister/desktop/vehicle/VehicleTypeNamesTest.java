package com.twister.desktop.vehicle;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class VehicleTypeNamesTest {

    private static final Locale RUSSIAN = Locale.of("ru");

    private final FxMessages messages = new FxMessages(russianTypes(), RUSSIAN);

    @Test
    void aSeededTypeIsShownInTheSelectedLanguage() {
        assertThat(VehicleTypeNames.of("E_SCOOTER", messages)).isEqualTo("Электросамокат");
        assertThat(VehicleTypeNames.converter(messages).toString(new VehicleTypeChoice(3, "E_SCOOTER")))
                .isEqualTo("Электросамокат");
    }

    @Test
    void aTypeWithoutANameInTheBundlesIsShownByItsCode() {
        assertThat(VehicleTypeNames.of("Trike", messages)).isEqualTo("Trike");
        assertThat(VehicleTypeNames.of(null, messages)).isNull();
        assertThat(VehicleTypeNames.converter(messages).toString(null)).isEmpty();
    }

    private static StaticMessageSource russianTypes() {
        var source = new StaticMessageSource();
        source.addMessage("vehicle.type.E_SCOOTER", RUSSIAN, "Электросамокат");
        return source;
    }
}

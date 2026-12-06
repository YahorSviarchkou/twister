package com.twister.fx.javafx;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.fx.javafx.testing.Fx;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Labeled;
import javafx.scene.control.skin.DatePickerSkin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.bootstrap.DefaultBootstrapContext;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class DefaultLocaleTest {

    private static final Locale RUSSIA = Locale.forLanguageTag("ru-RU");

    private Locale display;
    private Locale format;
    private Locale computer;

    @BeforeEach
    void russianComputer() {
        computer = Locale.getDefault();
        display = Locale.getDefault(Locale.Category.DISPLAY);
        format = Locale.getDefault(Locale.Category.FORMAT);
        Locale.setDefault(RUSSIA);
    }

    @AfterEach
    void restoreTheComputer() {
        Locale.setDefault(computer);
        Locale.setDefault(Locale.Category.DISPLAY, display);
        Locale.setDefault(Locale.Category.FORMAT, format);
    }

    @Test
    void theSelectedLanguageBecomesTheDefaultForTextsAndFormats() {
        prepareEnvironment(Map.of("twister.javafx.locale", "en_US"));

        assertThat(Locale.getDefault(Locale.Category.DISPLAY)).isEqualTo(Locale.US);
        assertThat(Locale.getDefault(Locale.Category.FORMAT)).isEqualTo(Locale.US);
    }

    @Test
    void withoutThePropertyTheDefaultOfTheStarterWins() {
        prepareEnvironment(Map.of());

        assertThat(Locale.getDefault()).isEqualTo(Locale.US);
    }

    @Test
    void theDatePickerPopupNamesMonthsAndWeekdaysInTheSelectedLanguage() throws Exception {
        Fx.start();
        prepareEnvironment(Map.of("twister.javafx.locale", "en_US"));

        Node popup = Fx.call(() -> {
            var picker = new DatePicker(LocalDate.of(2026, 3, 16));
            var skin = new DatePickerSkin(picker);
            picker.setSkin(skin);
            return skin.getPopupContent();
        });

        assertThat(texts(popup, ".month-year-pane .spinner-label")).contains("March");
        assertThat(texts(popup, ".day-name-cell")).contains("Mon", "Sun");
    }

    private static void prepareEnvironment(Map<String, Object> properties) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test", properties));
        new DefaultLocale()
                .onApplicationEvent(new ApplicationEnvironmentPreparedEvent(
                        new DefaultBootstrapContext(), new SpringApplication(), new String[0], environment));
    }

    private static List<String> texts(Node root, String selector) {
        return root.lookupAll(selector).stream()
                .map(node -> ((Labeled) node).getText())
                .toList();
    }
}

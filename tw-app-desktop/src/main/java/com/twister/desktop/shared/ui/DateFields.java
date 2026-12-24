package com.twister.desktop.shared.ui;

import java.time.LocalDate;
import java.util.Optional;
import javafx.application.Platform;
import javafx.beans.property.StringProperty;
import javafx.scene.control.DatePicker;
import javafx.util.StringConverter;

/** Date pickers that understand {@linkplain LocalizedDates common ways to type a date} and say when they do not. */
public final class DateFields {

    /** The message key for typed text that is no date. */
    public static final String UNREADABLE = "date.unreadable";

    private DateFields() {}

    /**
     * Text that is no date leaves the picker without a value, so that nothing can be stored with the date chosen
     * before; the text stays to be corrected, with {@link #UNREADABLE} as the error until it is edited.
     */
    public static void bind(DatePicker picker, LocalizedDates dates, StringProperty errorKey) {
        picker.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : dates.format(date);
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                Optional<LocalDate> typed = dates.parse(text);
                if (typed.isEmpty()) {
                    // The picker empties its text right after this call, as it has no value then.
                    Platform.runLater(() -> refuse(picker, text, errorKey));
                }
                return typed.orElse(null);
            }
        });
        picker.getEditor().textProperty().addListener((observable, before, text) -> {
            if (UNREADABLE.equals(errorKey.get())) {
                errorKey.set(null);
            }
        });
    }

    private static void refuse(DatePicker picker, String text, StringProperty errorKey) {
        // Something else was chosen or typed meanwhile.
        String now = picker.getEditor().getText();
        if (picker.getValue() != null || !(now.isEmpty() || now.equals(text))) {
            return;
        }
        picker.getEditor().setText(text);
        errorKey.set(UNREADABLE);
    }
}

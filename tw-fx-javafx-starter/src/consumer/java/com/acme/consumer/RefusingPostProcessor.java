package com.acme.consumer;

import com.twister.fx.javafx.StartRefusedException;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;

/** With {@code --consumer.refuse}, refuses the start, then reports the alert and confirms it as a user would. */
class RefusingPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.containsProperty("consumer.refuse")) {
            return;
        }
        Platform.runLater(() -> Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window window : change.getAddedSubList()) {
                    if (window.getScene() != null && window.getScene().getRoot() instanceof DialogPane pane) {
                        Platform.runLater(() -> {
                            System.out.println("ALERT " + ((Stage) window).getTitle() + ": " + pane.getContentText());
                            ((Button) pane.lookupButton(pane.getButtonTypes().getFirst())).fire();
                        });
                    }
                }
            }
        }));
        throw new StartRefusedException("Consumer", "Already running");
    }
}

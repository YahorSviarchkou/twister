package com.twister.desktop.backup;

import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.workshop.WorkshopView;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.value.ChangeListener;
import javafx.fxml.FXML;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

/** One line on the first screen when copying has not worked for two days, with the way to the settings section. */
@FxView
public class BackupNoticeView {

    // The copy at the start may fail after the screen was opened, and two days may pass while it is open.
    private static final Duration CHECK = Duration.minutes(1);

    private final BackupSettingsViewModel model;
    private final DesktopSession session;
    private final Navigator navigator;
    // A field, so that the session, which outlives the screen, forgets exactly this one.
    private final ChangeListener<Number> onSession;

    @FXML
    private HBox root;

    public BackupNoticeView(BackupSettingsViewModel model, DesktopSession session, Navigator navigator) {
        this.model = model;
        this.session = session;
        this.navigator = navigator;
        this.onSession = (observable, before, now) -> model.load();
    }

    @FXML
    void initialize() {
        root.visibleProperty().bind(model.overdueProperty());
        root.managedProperty().bind(root.visibleProperty());
        var check = new Timeline(new KeyFrame(CHECK, event -> model.load()));
        check.setCycleCount(Animation.INDEFINITE);
        root.sceneProperty().addListener((observable, before, scene) -> {
            session.generationProperty().removeListener(onSession);
            check.stop();
            if (scene != null) {
                session.generationProperty().addListener(onSession);
                model.load();
                check.play();
            }
        });
    }

    @FXML
    void openSettings() {
        navigator.switchTo(WorkshopView.class, WorkshopView::showBackups);
    }
}

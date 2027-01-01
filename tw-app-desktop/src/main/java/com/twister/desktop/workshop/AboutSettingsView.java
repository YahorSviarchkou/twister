package com.twister.desktop.workshop;

import com.twister.fx.javafx.error.LogLocation;
import com.twister.fx.javafx.view.FxView;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;

/** The last section of the settings screen: what to tell and send when asking for help. */
@FxView
public class AboutSettingsView {

    private final LogLocation log;
    private final String installed;

    @FXML
    private Label version;

    @FXML
    private Label logFile;

    @FXML
    private Button openLog;

    /** @param build missing only when the classes were compiled without Gradle, as an IDE may do */
    public AboutSettingsView(LogLocation log, ObjectProvider<BuildProperties> build) {
        this.log = log;
        BuildProperties properties = build.getIfAvailable();
        this.installed = properties == null ? "—" : properties.getVersion();
    }

    @FXML
    void initialize() {
        version.setText(installed);
        boolean hasFile = log.file() != null;
        logFile.setText(hasFile ? log.file().toString() : "—");
        openLog.setDisable(!hasFile);
    }

    @FXML
    void openLog() {
        log.openFolder();
    }
}

package com.twister.desktop.access;

import com.twister.fx.javafx.view.FxView;
import javafx.fxml.FXML;
import javafx.scene.layout.VBox;

/** Offers an owner without a saved recovery code to create one now or later. */
@FxView
public class RecoveryCodeOfferDialog {

    @FXML
    private VBox root;

    private boolean accepted;

    /** Whether the owner chose to create the code now. */
    public boolean accepted() {
        return accepted;
    }

    @FXML
    void create() {
        accepted = true;
        root.getScene().getWindow().hide();
    }

    @FXML
    void later() {
        root.getScene().getWindow().hide();
    }
}

package com.twister.desktop.shared.ui;

import javafx.beans.DefaultProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * The title of a screen or a section with its actions on the right. In FXML: {@code <SectionHeader text="%key">}
 * with the buttons as children.
 */
@DefaultProperty("actions")
public class SectionHeader extends HBox {

    private final Label title = new Label();
    private final Region gap = new Region();
    private final ObservableList<Node> actions = FXCollections.observableArrayList();

    public SectionHeader() {
        getStyleClass().add("tw-section-header");
        title.getStyleClass().add("tw-section-title");
        setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(gap, Priority.ALWAYS);
        getChildren().setAll(title, gap);
        actions.addListener((ListChangeListener<Node>) change -> {
            getChildren().setAll(title, gap);
            getChildren().addAll(actions);
        });
    }

    public StringProperty textProperty() {
        return title.textProperty();
    }

    public String getText() {
        return title.getText();
    }

    public void setText(String text) {
        title.setText(text);
    }

    public ObservableList<Node> getActions() {
        return actions;
    }
}

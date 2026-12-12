package com.twister.desktop.order.card;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.MoneyLabel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.reference.ServiceTypeRow;
import com.twister.workflow.stock.SpareRow;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.binding.Bindings;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * The window to add a work item with its parts, or to propose extra work during the repair; see
 * {@link WorkItemDialogViewModel}.
 */
@FxView
public class WorkItemDialog {

    private final WorkItemDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private ComboBox<ServiceTypeRow> service;

    @FXML
    private TextField labour;

    @FXML
    private VBox parts;

    @FXML
    private ComboBox<SpareRow> spare;

    @FXML
    private Button addPart;

    @FXML
    private Label total;

    @FXML
    private Label extraWorkHint;

    @FXML
    private Label error;

    @FXML
    private Button saveButton;

    @FXML
    private Button cancelButton;

    public WorkItemDialog(WorkItemDialogViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        service.setItems(model.serviceChoices());
        service.setConverter(picked(row -> row.price() == null
                ? row.name()
                : messages.get("workItemDialog.service.choice", row.name(), money(row.price()))));
        service.valueProperty().bindBidirectional(model.serviceProperty());
        labour.textProperty().bindBidirectional(model.labourProperty());
        spare.setItems(model.spareChoices());
        spare.setConverter(picked(row -> messages.get(
                "workItemDialog.spare.choice",
                row.name(),
                row.price() == null ? "" : money(row.price()),
                row.stockQuantity())));
        addPart.disableProperty().bind(spare.valueProperty().isNull());
        model.parts().addListener((ListChangeListener<PartDraft>) change -> showParts());
        total.textProperty()
                .bind(Bindings.createStringBinding(
                        () -> model.totalProperty().get() == null
                                ? ""
                                : money(model.totalProperty().get()),
                        model.totalProperty()));
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        // One click stores once: the buttons and the window wait while the use case runs.
        saveButton.disableProperty().bind(model.busyProperty());
        cancelButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
        model.load();
    }

    public void prepare(OrderId id, OrderStatus status, WorkItemDialogViewModel.Mode mode) {
        model.prepare(id, status, mode);
        boolean extraWork = mode == WorkItemDialogViewModel.Mode.EXTRA_WORK;
        extraWorkHint.setVisible(extraWork);
        extraWorkHint.setManaged(extraWork);
        saveButton.setText(messages.get(extraWork ? "workItemDialog.extraWork.save" : "workItemDialog.save"));
    }

    public void whenStale(Runnable action) {
        model.errorKeyProperty().addListener((observable, before, key) -> {
            if ("order.stale".equals(key)) {
                if (root.getScene() != null) {
                    close();
                }
                action.run();
            }
        });
    }

    /** Whether the item was added before the window closed. */
    public boolean saved() {
        return model.savedProperty().get();
    }

    /** Called with the stored item once the use case succeeded, even if the window was closed meanwhile. */
    public void whenSaved(Consumer<WorkItemId> action) {
        model.whenSaved(action);
    }

    @FXML
    void addPart() {
        model.addPart(spare.getValue());
        spare.setValue(null);
    }

    @FXML
    void save() {
        model.save();
    }

    @FXML
    void close() {
        if (model.busyProperty().get()) {
            return;
        }
        root.getScene().getWindow().hide();
    }

    private void showParts() {
        parts.getChildren().setAll(model.parts().stream().map(this::partLine).toList());
    }

    private Node partLine(PartDraft part) {
        var name = new Label(part.spare().name());
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        var quantity = new TextField();
        quantity.setPrefColumnCount(4);
        quantity.getStyleClass().add("tw-num");
        quantity.setPromptText(messages.get("workItemDialog.quantity"));
        quantity.setTooltip(new Tooltip(messages.get("workItemDialog.quantity")));
        quantity.textProperty().bindBidirectional(part.quantityProperty());
        var price = new TextField();
        price.setPrefColumnCount(8);
        price.getStyleClass().add("tw-num");
        price.setPromptText(messages.get("workItemDialog.unitPrice"));
        price.setTooltip(new Tooltip(messages.get("workItemDialog.unitPrice")));
        price.textProperty().bindBidirectional(part.unitPriceProperty());
        var lineTotal = new MoneyLabel(messages.locale());
        lineTotal.moneyProperty().bind(part.totalProperty());
        var remove = new Button(null, new FontIcon(Feather.X));
        remove.getStyleClass().add("flat");
        remove.setTooltip(new Tooltip(messages.get("workItemDialog.removePart")));
        remove.setAccessibleText(messages.get("workItemDialog.removePart"));
        remove.setOnAction(event -> model.removePart(part));
        var line = new HBox(8, name, quantity, price, lineTotal, remove);
        line.setAlignment(Pos.CENTER_LEFT);
        return line;
    }

    private String money(Money amount) {
        return MoneyFormat.format(amount, messages.locale());
    }

    private static <T> StringConverter<T> picked(Function<T, String> text) {
        return new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : text.apply(value);
            }

            @Override
            public T fromString(String typed) {
                throw new UnsupportedOperationException("picked from the list, not typed");
            }
        };
    }
}

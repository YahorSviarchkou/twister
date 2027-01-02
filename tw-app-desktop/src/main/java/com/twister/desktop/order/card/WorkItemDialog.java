package com.twister.desktop.order.card;

import com.twister.desktop.reference.ServiceTypeDialog;
import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.NumberField;
import com.twister.desktop.stock.SpareDialog;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.SuspendableDialog;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.reference.ServiceTypeRow;
import com.twister.workflow.stock.SpareRow;
import java.util.Optional;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * The window to add a work item with its parts, or to propose extra work during the repair; see
 * {@link WorkItemDialogViewModel}.
 */
@FxView
public class WorkItemDialog implements SuspendableDialog {

    private static final double PARTS_HEIGHT = 240;

    private final WorkItemDialogViewModel model;
    private final FxMessages messages;
    private final Dialogs dialogs;

    @FXML
    private VBox root;

    @FXML
    private ComboBox<ServiceTypeRow> service;

    @FXML
    private VBox servicesEmpty;

    @FXML
    private Button createService;

    @FXML
    private Label servicesOwnerAdds;

    @FXML
    private NumberField labour;

    @FXML
    private ScrollPane partsScroll;

    @FXML
    private VBox parts;

    @FXML
    private ComboBox<SpareRow> spare;

    @FXML
    private Button addPart;

    @FXML
    private VBox sparesEmpty;

    @FXML
    private Button createSpare;

    @FXML
    private Label sparesOwnerAdds;

    @FXML
    private Label labourTotal;

    @FXML
    private Label partsTotal;

    @FXML
    private Label total;

    @FXML
    private Label totalHint;

    @FXML
    private Label extraWorkHint;

    @FXML
    private Label error;

    @FXML
    private Button saveButton;

    @FXML
    private Button cancelButton;

    public WorkItemDialog(WorkItemDialogViewModel model, FxMessages messages, Dialogs dialogs) {
        this.model = model;
        this.messages = messages;
        this.dialogs = dialogs;
    }

    @FXML
    void initialize() {
        service.setItems(model.serviceChoices());
        service.setConverter(picked(row -> row.price() == null
                ? row.name()
                : messages.get("workItemDialog.service.choice", row.name(), money(row.price()))));
        service.valueProperty().bindBidirectional(model.serviceProperty());
        labour.textProperty().bindBidirectional(model.labourProperty());
        labour.reportTo(model.errorKeyProperty(), "money.severalValues");
        spare.setItems(model.spareChoices());
        spare.setConverter(picked(row -> messages.get(
                "workItemDialog.spare.choice",
                row.name(),
                row.price() == null ? "" : money(row.price()),
                row.stockQuantity())));
        spare.setCellFactory(list -> new SpareCell());
        spare.setButtonCell(new SpareCell());
        spare.valueProperty().bindBidirectional(model.spareProperty());
        addPart.disableProperty().bind(spare.valueProperty().isNull());
        // An empty price list or catalogue shows the way to fill it instead of a picker with nothing to pick.
        showInstead(servicesEmpty, model.servicesEmptyProperty(), service);
        showFor(createService, servicesOwnerAdds, model.mayCreateServiceProperty());
        showInstead(sparesEmpty, model.sparesEmptyProperty(), spare, addPart);
        showFor(createSpare, sparesOwnerAdds, model.mayCreateSpareProperty());
        model.parts().addListener((ListChangeListener<PartDraft>) change -> showParts());
        partsScroll.visibleProperty().bind(Bindings.isNotEmpty(model.parts()));
        partsScroll.managedProperty().bind(partsScroll.visibleProperty());
        // The parts take the height they need up to a bound, then scroll; the window follows (see ContentFit).
        partsScroll.prefViewportHeightProperty().bind(Bindings.min(PARTS_HEIGHT, parts.heightProperty()));
        bindAmount(labourTotal, model.labourTotalProperty());
        bindAmount(partsTotal, model.partsTotalProperty());
        bindAmount(total, model.totalProperty());
        MessageLabels.bind(totalHint, model.totalHintKeyProperty(), messages);
        totalHint.visibleProperty().bind(model.totalHintKeyProperty().isNotNull());
        totalHint.managedProperty().bind(totalHint.visibleProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        // One click stores once: the buttons and the window wait while the use case runs.
        saveButton.disableProperty().bind(model.saveBlocked());
        cancelButton.disableProperty().bind(model.busyProperty());
        createService.disableProperty().bind(model.busyProperty());
        createSpare.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.savedProperty().addListener((observable, before, saved) -> {
            if (saved) {
                close();
            }
        });
        model.load();
    }

    public void prepare(OrderId id, WorkItemDialogViewModel.Mode mode) {
        model.prepare(id, mode);
        boolean extraWork = mode == WorkItemDialogViewModel.Mode.EXTRA_WORK;
        extraWorkHint.setVisible(extraWork);
        extraWorkHint.setManaged(extraWork);
        saveButton.setText(messages.get(extraWork ? "workItemDialog.extraWork.save" : "workItemDialog.save"));
    }

    /** The window stays open with the typed item and the message; the action refreshes what is behind it. */
    public void whenChangedMeanwhile(Runnable action) {
        model.whenChangedMeanwhile(action);
    }

    /** The item, if it was added before the window closed. */
    public Optional<WorkItemId> added() {
        return Optional.ofNullable(model.added());
    }

    @FXML
    void createService() {
        // Reloaded even unsaved: a save that finished after the window was closed still fills the list.
        dialogs.showModal(
                ServiceTypeDialog.class,
                "serviceTypeDialog.title.new",
                controller -> {},
                closed -> model.reloadChoices(closed.saved() ? closed.stored() : null, null));
    }

    @FXML
    void createSpare() {
        dialogs.showModal(
                SpareDialog.class,
                "spareDialog.title.new",
                controller -> {},
                closed -> model.reloadChoices(null, closed.saved() ? closed.stored() : null));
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
        DialogWindow.close(root);
    }

    /** Shows the empty state in place of the picker while the list behind it is empty. */
    private static void showInstead(Node emptyState, ReadOnlyBooleanProperty empty, Node... picker) {
        shownWhile(emptyState, empty);
        for (Node node : picker) {
            shownWhile(node, empty.not());
        }
    }

    /** Shows the action to those allowed to take it, and tells everyone else who takes it. */
    private static void showFor(Node action, Node whoActs, ReadOnlyBooleanProperty allowed) {
        shownWhile(action, allowed);
        shownWhile(whoActs, allowed.not());
    }

    private static void shownWhile(Node node, ObservableBooleanValue condition) {
        node.visibleProperty().bind(condition);
        node.managedProperty().bind(node.visibleProperty());
    }

    private void showParts() {
        parts.getChildren().setAll(model.parts().stream().map(this::partLine).toList());
    }

    private Node partLine(PartDraft part) {
        var name = new Label(part.spare().name());
        name.setWrapText(true);
        name.setMinWidth(0);
        name.setMinHeight(Region.USE_PREF_SIZE);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);
        var quantity = new NumberField();
        quantity.reportTo(model.errorKeyProperty(), "quantity.severalValues");
        quantity.setPrefColumnCount(4);
        quantity.getStyleClass().add("tw-num");
        quantity.setPromptText(messages.get("workItemDialog.quantity"));
        quantity.setTooltip(new Tooltip(messages.get("workItemDialog.quantity")));
        quantity.textProperty().bindBidirectional(part.quantityProperty());
        var price = new NumberField();
        price.reportTo(model.errorKeyProperty(), "money.severalValues");
        price.setPrefColumnCount(8);
        price.getStyleClass().add("tw-num");
        price.setPromptText(messages.get("workItemDialog.unitPrice"));
        price.setTooltip(new Tooltip(messages.get("workItemDialog.unitPrice")));
        price.textProperty().bindBidirectional(part.unitPriceProperty());
        var lineTotal = new Label();
        lineTotal.getStyleClass().addAll("tw-num", "tw-money");
        bindAmount(lineTotal, part.totalProperty());
        var remove = new Button(null, new FontIcon(Feather.X));
        remove.getStyleClass().add("flat");
        remove.setTooltip(new Tooltip(messages.get("workItemDialog.removePart")));
        remove.setAccessibleText(messages.get("workItemDialog.removePart"));
        remove.setOnAction(event -> model.removePart(part));
        var line = new HBox(8, name, quantity, price, lineTotal, remove);
        line.setAlignment(Pos.CENTER_LEFT);
        return line;
    }

    private void bindAmount(Label label, ObservableValue<Money> amount) {
        label.setMinWidth(Region.USE_PREF_SIZE);
        label.textProperty()
                .bind(Bindings.createStringBinding(
                        () -> {
                            Money value = amount.getValue();
                            return value == null ? messages.get("workItemDialog.amount.none") : money(value);
                        },
                        amount));
    }

    private String money(Money amount) {
        return MoneyFormat.format(amount, messages.locale());
    }

    /**
     * A spare on as many lines as its text needs, in the list and in the closed picker alike, so that a long name is
     * not cut off.
     */
    private final class SpareCell extends ListCell<SpareRow> {

        SpareCell() {
            setWrapText(true);
            // Let the picker width size the cell instead of measuring the spare on one line.
            setPrefWidth(0);
            // The closed picker asks the height before it gives the width (see computePrefHeight). A layout asked
            // for while the picker lays out the cell does not reach the window, so it is asked for after that.
            widthProperty().addListener((observable, before, width) -> Platform.runLater(this::requestLayout));
        }

        @Override
        protected void updateItem(SpareRow row, boolean empty) {
            super.updateItem(row, empty);
            setText(empty || row == null ? null : spare.getConverter().toString(row));
        }

        // A picker has no width bias and asks without a width: the cell then wraps at the width it was last given.
        @Override
        protected double computePrefHeight(double width) {
            return super.computePrefHeight(width < 0 && getWidth() > 0 ? getWidth() : width);
        }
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

package com.twister.desktop.print;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.order.OrderId;
import com.twister.domain.workshop.PaperFormat;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.print.IntakeDocuments;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.transform.Scale;

/** The print preview of the intake documents; see {@link PrintPreviewViewModel}. Open it through {@link PrintPreview}. */
@FxView
public class PrintPreviewDialog {

    private static final KeyCombination PRINT = new KeyCodeCombination(KeyCode.P, KeyCombination.SHORTCUT_DOWN);
    // A4 at one screen pixel per point fits the dialog; the roll is shown at its real size on a 96 dpi screen.
    private static final double A4_SCALE = 1;
    private static final double ROLL_SCALE = 96.0 / 72;
    private static final double ROLL_MARGIN = 8;

    private final PrintPreviewViewModel model;
    private final FxMessages messages;

    @FXML
    private BorderPane root;

    @FXML
    private ComboBox<String> printer;

    @FXML
    private Label noPrinters;

    @FXML
    private RadioButton a4;

    @FXML
    private RadioButton roll;

    @FXML
    private Label rollMissing;

    @FXML
    private VBox workshopMissing;

    @FXML
    private Hyperlink openWorkshop;

    @FXML
    private Label error;

    @FXML
    private VBox pages;

    @FXML
    private Button print;

    private final ToggleGroup paper = new ToggleGroup();
    private boolean workshopWanted;

    public PrintPreviewDialog(PrintPreviewViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        printer.setItems(model.printerNames());
        printer.valueProperty().bindBidirectional(model.printerProperty());
        showWhen(noPrinters, model.documentsProperty().isNotNull().and(Bindings.isEmpty(model.printerNames())));
        bindPaper();
        showWhen(rollMissing, model.rollMissingProperty());
        showWhen(workshopMissing, model.workshopMissingProperty());
        showWhen(openWorkshop, model.mayOpenWorkshopProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        print.disableProperty().bind(model.canPrintProperty().not());
        model.documentsProperty().addListener((observable, before, now) -> showPages());
        model.paperFormatProperty().addListener((observable, before, now) -> showPages());
        model.printedProperty().addListener((observable, before, printed) -> {
            if (printed) {
                close();
            }
        });
        root.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (PRINT.match(event)) {
                event.consume();
                model.print();
            }
        });
    }

    public void prepare(OrderId orderId) {
        model.prepare(orderId);
    }

    /** Whether the printer took the documents before the window closed. */
    public boolean printed() {
        return model.printedProperty().get();
    }

    /** Whether the window closed to fill in the workshop's details. */
    public boolean workshopWanted() {
        return workshopWanted;
    }

    @FXML
    void print() {
        model.print();
    }

    @FXML
    void openWorkshop() {
        workshopWanted = true;
        close();
    }

    @FXML
    void close() {
        root.getScene().getWindow().hide();
    }

    private void bindPaper() {
        a4.setToggleGroup(paper);
        a4.setUserData(PaperFormat.A4);
        roll.setToggleGroup(paper);
        roll.setUserData(PaperFormat.ROLL_80);
        selectPaper(model.paperFormatProperty().get());
        model.paperFormatProperty().addListener((observable, before, now) -> selectPaper(now));
        paper.selectedToggleProperty().addListener((observable, before, now) -> {
            if (now != null) {
                model.paperFormatProperty().set((PaperFormat) now.getUserData());
            }
        });
    }

    private void selectPaper(PaperFormat format) {
        Toggle wanted = format == PaperFormat.ROLL_80 ? roll : a4;
        if (paper.getSelectedToggle() != wanted) {
            paper.selectToggle(wanted);
        }
    }

    private void showPages() {
        IntakeDocuments documents = model.documentsProperty().get();
        if (documents == null) {
            pages.getChildren().clear();
            return;
        }
        PaperFormat format = model.paperFormatProperty().get();
        var builder = new IntakePages(messages);
        var shown = switch (format) {
            case A4 ->
                builder
                        .build(
                                documents,
                                format,
                                IntakePages.A4_WIDTH - 2 * IntakePages.A4_MARGIN,
                                IntakePages.A4_HEIGHT - 2 * IntakePages.A4_MARGIN)
                        .stream()
                        .map(page -> sheet(page, A4_SCALE, IntakePages.A4_MARGIN))
                        .toList();
            case ROLL_80 ->
                builder.build(documents, format, IntakePages.ROLL_WIDTH, Double.MAX_VALUE).stream()
                        .map(page -> sheet(page, ROLL_SCALE, ROLL_MARGIN))
                        .toList();
        };
        pages.getChildren().setAll(shown);
    }

    // The page keeps its own transform when it was scaled to fit; the preview's scale goes on a group around it, and
    // the outer group measures the scaled result.
    // TODO(discuss): the page was styled in the scene IntakePages lays it out in and moves into this dialog's scene;
    // in tests such a move made JavaFX report CSS lookup errors about once in twenty. Lay the pages out in the
    // dialog's scene, or show snapshots of them?
    private static Node sheet(Region page, double scale, double margin) {
        var scaled = new Group(page);
        scaled.getTransforms().add(new Scale(scale, scale));
        var sheet = new StackPane(new Group(scaled));
        sheet.setPadding(new Insets(margin * scale));
        sheet.getStyleClass().add("tw-print-paper");
        sheet.setMaxWidth(Region.USE_PREF_SIZE);
        return sheet;
    }

    private static void showWhen(Node node, ObservableValue<Boolean> condition) {
        node.visibleProperty().bind(condition);
        node.managedProperty().bind(node.visibleProperty());
    }
}

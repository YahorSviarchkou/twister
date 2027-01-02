package com.twister.desktop.print;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.order.OrderId;
import com.twister.domain.workshop.PaperFormat;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.util.List;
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
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleButton;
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

/** The print preview of a document; see {@link PrintPreviewViewModel}. Open it through {@link PrintPreview}. */
@FxView
public class PrintPreviewDialog {

    private static final KeyCombination PRINT = new KeyCodeCombination(KeyCode.P, KeyCombination.SHORTCUT_DOWN);
    private static final double ROLL_MARGIN = 8;

    private final PrintPreviewViewModel model;
    private final FxMessages messages;

    @FXML
    private BorderPane root;

    @FXML
    private ToggleButton fitWidth;

    @FXML
    private ToggleButton wholePage;

    @FXML
    private Label percent;

    @FXML
    private ScrollPane preview;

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
    private VBox settingsMissing;

    @FXML
    private Label workshopMissing;

    @FXML
    private Label currencyMissing;

    @FXML
    private Hyperlink openWorkshop;

    @FXML
    private Label error;

    @FXML
    private VBox pages;

    @FXML
    private Button print;

    private final ToggleGroup paper = new ToggleGroup();
    private final PreviewZoom zoom = new PreviewZoom();
    private boolean workshopWanted;

    public PrintPreviewDialog(PrintPreviewViewModel model, FxMessages messages) {
        this.model = model;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        printer.setItems(model.printerNames());
        printer.valueProperty().bindBidirectional(model.printerProperty());
        showWhen(noPrinters, model.documentProperty().isNotNull().and(Bindings.isEmpty(model.printerNames())));
        bindPaper();
        bindZoom();
        showWhen(rollMissing, model.rollMissingProperty());
        showWhen(settingsMissing, model.workshopMissingProperty().or(model.currencyMissingProperty()));
        showWhen(workshopMissing, model.workshopMissingProperty());
        showWhen(currencyMissing, model.currencyMissingProperty());
        showWhen(openWorkshop, model.mayOpenWorkshopProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        showWhen(error, model.errorKeyProperty().isNotNull());
        print.disableProperty().bind(model.canPrintProperty().not());
        model.documentProperty().addListener((observable, before, now) -> showPages());
        // The pages are styled in this window, so they wait for it.
        root.sceneProperty().addListener((observable, before, now) -> showPages());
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

    /**
     * For the intake receipt and the order tag.
     *
     * @param reprint whether the receipt is marked as printed again
     */
    public void prepare(OrderId orderId, boolean reprint) {
        model.prepare(orderId, reprint);
    }

    public void prepareWorkReceipt(OrderId orderId) {
        model.prepareWorkReceipt(orderId);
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
    void zoomIn() {
        zoom.in();
    }

    @FXML
    void zoomOut() {
        zoom.out();
    }

    @FXML
    void openWorkshop() {
        workshopWanted = true;
        close();
    }

    @FXML
    void close() {
        DialogWindow.close(root);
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

    private void bindZoom() {
        // A plain flag for each button: a second click on the chosen one keeps it, and a step leaves both off.
        bindFit(fitWidth, PreviewZoom.Fit.WIDTH);
        bindFit(wholePage, PreviewZoom.Fit.WHOLE_PAGE);
        percent.textProperty()
                .bind(Bindings.createStringBinding(
                        () -> messages.get(
                                "print.zoom.percent",
                                Math.round(zoom.percentProperty().get())),
                        zoom.percentProperty()));
        // A fitted page needs no bar for its width; one that comes for a rounded pixel would change what it is fitted
        // to.
        preview.hbarPolicyProperty()
                .bind(Bindings.when(zoom.fitProperty().isNull())
                        .then(ScrollPane.ScrollBarPolicy.AS_NEEDED)
                        .otherwise(ScrollPane.ScrollBarPolicy.NEVER));
        preview.viewportBoundsProperty().addListener((observable, before, now) -> {
            Insets desk = pages.getPadding();
            zoom.setSpace(
                    now.getWidth() - desk.getLeft() - desk.getRight(),
                    now.getHeight() - desk.getTop() - desk.getBottom());
        });
    }

    private void bindFit(ToggleButton button, PreviewZoom.Fit fit) {
        button.setSelected(zoom.fitProperty().get() == fit);
        zoom.fitProperty().addListener((observable, before, now) -> button.setSelected(now == fit));
        button.setOnAction(event -> {
            zoom.fitProperty().set(fit);
            button.setSelected(true);
        });
    }

    private void showPages() {
        pages.getChildren().clear();
        PrintedDocument document = model.documentProperty().get();
        if (document == null || root.getScene() == null) {
            return;
        }
        PaperFormat format = model.paperFormatProperty().get();
        boolean a4Paper = format == PaperFormat.A4;
        double margin = a4Paper ? DocumentPages.A4_MARGIN : ROLL_MARGIN;
        double width = a4Paper ? DocumentPages.A4_WIDTH - 2 * margin : DocumentPages.ROLL_WIDTH;
        double height = a4Paper ? DocumentPages.A4_HEIGHT - 2 * margin : Double.MAX_VALUE;
        List<Region> shown = document.pages(
                messages, format, width, height, page -> pages.getChildren().add(sheet(page, margin)));
        double tallest = shown.stream()
                .mapToDouble(page -> page.getBoundsInParent().getHeight())
                .max()
                .orElse(0);
        zoom.setPaper(width + 2 * margin, tallest + 2 * margin);
    }

    // The page keeps its own transform when it was scaled to fit; the zoom goes on a group around it, and the outer
    // group measures the scaled result.
    private Node sheet(Region page, double margin) {
        var scale = new Scale();
        scale.xProperty().bind(Bindings.createDoubleBinding(zoom::scale, zoom.percentProperty()));
        scale.yProperty().bind(scale.xProperty());
        var scaled = new Group(page);
        scaled.getTransforms().add(scale);
        var sheet = new StackPane(new Group(scaled));
        sheet.paddingProperty()
                .bind(Bindings.createObjectBinding(() -> new Insets(margin * zoom.scale()), zoom.percentProperty()));
        sheet.getStyleClass().add("tw-print-paper");
        sheet.setMaxWidth(Region.USE_PREF_SIZE);
        return sheet;
    }

    private static void showWhen(Node node, ObservableValue<Boolean> condition) {
        node.visibleProperty().bind(condition);
        node.managedProperty().bind(node.visibleProperty());
    }
}

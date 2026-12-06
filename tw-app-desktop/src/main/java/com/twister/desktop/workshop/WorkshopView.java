package com.twister.desktop.workshop;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.workshop.PaperFormat;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import java.util.Map;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

/** The owner's screen of the workshop's details and print settings; see {@link WorkshopViewModel}. */
@FxView
public class WorkshopView {

    private static final KeyCombination SAVE = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN);
    private static final PseudoClass DANGER = PseudoClass.getPseudoClass("danger");

    private final WorkshopViewModel model;
    private final Notifier notifier;
    private final FxMessages messages;
    private final ToggleGroup paperFormats = new ToggleGroup();

    @FXML
    private VBox root;

    @FXML
    private Button save;

    @FXML
    private TextInputControl name;

    @FXML
    private TextInputControl taxId;

    @FXML
    private TextInputControl phone;

    @FXML
    private TextInputControl email;

    @FXML
    private TextInputControl address;

    @FXML
    private TextInputControl website;

    @FXML
    private TextArea intakeTerms;

    @FXML
    private ToggleButton a4;

    @FXML
    private ToggleButton roll80;

    @FXML
    private Label error;

    public WorkshopView(WorkshopViewModel model, Notifier notifier, FxMessages messages) {
        this.model = model;
        this.notifier = notifier;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        taxId.textProperty().bindBidirectional(model.taxIdProperty());
        phone.textProperty().bindBidirectional(model.phoneProperty());
        email.textProperty().bindBidirectional(model.emailProperty());
        address.textProperty().bindBidirectional(model.addressProperty());
        website.textProperty().bindBidirectional(model.websiteProperty());
        intakeTerms.textProperty().bindBidirectional(model.intakeTermsProperty());
        bindPaperFormat();
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        var fields = Map.of(
                "name", name,
                "taxId", taxId,
                "phone", phone,
                "email", email,
                "address", address,
                "website", website,
                "intakeTerms", intakeTerms);
        model.errorField()
                .addListener((observable, before, field) ->
                        fields.forEach((key, input) -> input.pseudoClassStateChanged(DANGER, key.equals(field))));
        model.doneKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                notifier.success(key);
            }
        });
        save.disableProperty().bind(model.loadedProperty().not());
        root.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (SAVE.match(event)) {
                event.consume();
                save();
            }
        });
        model.load();
    }

    private void bindPaperFormat() {
        a4.setUserData(PaperFormat.A4);
        roll80.setUserData(PaperFormat.ROLL_80);
        a4.setToggleGroup(paperFormats);
        roll80.setToggleGroup(paperFormats);
        showPaperFormat(model.paperFormatProperty().get());
        model.paperFormatProperty().addListener((observable, before, now) -> showPaperFormat(now));
        paperFormats.selectedToggleProperty().addListener((observable, before, now) -> {
            if (now == null) {
                // A format is always chosen: clicking the selected one again keeps it.
                paperFormats.selectToggle(before);
            } else {
                model.paperFormatProperty().set((PaperFormat) now.getUserData());
            }
        });
    }

    private void showPaperFormat(PaperFormat format) {
        paperFormats.selectToggle(format == PaperFormat.ROLL_80 ? roll80 : a4);
    }

    @FXML
    void save() {
        if (!save.isDisabled()) {
            model.save();
        }
    }
}

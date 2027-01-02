package com.twister.desktop.workshop;

import com.twister.desktop.access.SignInSettingsView;
import com.twister.desktop.backup.BackupSettingsView;
import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.workshop.PaperFormat;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.fx.javafx.view.View;
import com.twister.fx.javafx.view.ViewLoader;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.beans.value.ObservableBooleanValue;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

/**
 * The settings screen: the workshop's details and print settings (see {@link WorkshopViewModel}), the copies of the
 * database ({@link BackupSettingsView}), the sign-in section of the access package
 * ({@link SignInSettingsView}) and {@link AboutSettingsView}. Each section but the last shows only for those who may use
 * it.
 */
@FxView
public class WorkshopView {

    private static final KeyCombination SAVE = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN);
    private static final PseudoClass DANGER = PseudoClass.getPseudoClass("danger");

    private final WorkshopViewModel model;
    private final ViewLoader views;
    private final Notifier notifier;
    private final FxMessages messages;
    private final ToggleGroup paperFormats = new ToggleGroup();
    private View<BackupSettingsView> backups;
    private View<SignInSettingsView> signIn;

    @FXML
    private VBox root;

    @FXML
    private ScrollPane scroll;

    @FXML
    private VBox sections;

    @FXML
    private VBox detailsPanel;

    @FXML
    private VBox printPanel;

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
    private ComboBox<Currency> currency;

    @FXML
    private TextArea intakeTerms;

    @FXML
    private TextArea warranty;

    @FXML
    private ToggleButton a4;

    @FXML
    private ToggleButton roll80;

    @FXML
    private Label error;

    public WorkshopView(WorkshopViewModel model, ViewLoader views, Notifier notifier, FxMessages messages) {
        this.model = model;
        this.views = views;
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
        warranty.textProperty().bindBidirectional(model.warrantyProperty());
        bindCurrency();
        bindPaperFormat();
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        for (Node workshopPart : List.of(detailsPanel, printPanel, save)) {
            shownWhile(workshopPart, model.mayManageProperty());
        }
        // Takes no room while empty, so it leaves no gap above the sign-in section.
        shownWhile(error, model.mayManageProperty().and(error.textProperty().isNotEmpty()));
        var fields = Map.of(
                "name", name,
                "taxId", taxId,
                "phone", phone,
                "email", email,
                "address", address,
                "website", website,
                "intakeTerms", intakeTerms,
                "warranty", warranty);
        model.errorField()
                .addListener((observable, before, field) ->
                        fields.forEach((key, input) -> input.pseudoClassStateChanged(DANGER, key.equals(field))));
        model.doneKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                notifier.success(key);
            }
        });
        save.disableProperty()
                .bind(model.loadedProperty()
                        .not()
                        .or(model.mayManageProperty().not())
                        .or(model.savingProperty()));
        root.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (SAVE.match(event)) {
                event.consume();
                save();
            }
        });
        backups = views.load(BackupSettingsView.class);
        signIn = views.load(SignInSettingsView.class);
        // TODO(discuss): settings sections are hard-coded here; a SettingsSection bean contribution would let new
        // sections (language) plug in without editing this screen.
        sections.getChildren()
                .addAll(
                        backups.root(),
                        signIn.root(),
                        views.load(AboutSettingsView.class).root());
        model.load();
    }

    /**
     * Brings the sign-in section into view and focuses its switch, for a screen that leads here to it; the section is
     * below the workshop's. Does nothing for a person who may not see it.
     */
    public void showSignIn() {
        bringIntoView(signIn.root(), signIn.controller()::focusSwitch);
    }

    /** Brings the copies section into view, as {@link #showSignIn()} does with its own. */
    public void showBackups() {
        Parent section = backups.root();
        if (section.isVisible()) {
            bringIntoView(section, backups.controller()::focus);
            return;
        }
        // It appears once its state is read.
        section.visibleProperty().addListener(new InvalidationListener() {
            @Override
            public void invalidated(Observable shown) {
                section.visibleProperty().removeListener(this);
                bringIntoView(section, backups.controller()::focus);
            }
        });
    }

    private void bringIntoView(Parent section, Runnable focus) {
        // The navigator prepares the screen before it is shown: positions are known only once it is laid out.
        Platform.runLater(() -> {
            if (!section.isVisible() || root.getScene() == null) {
                return;
            }
            root.getScene().getRoot().applyCss();
            root.getScene().getRoot().layout();
            double hidden = sections.getHeight() - scroll.getViewportBounds().getHeight();
            if (hidden > 0) {
                double top = section.getBoundsInParent().getMinY();
                scroll.setVvalue(scroll.getVmin() + Math.min(1, top / hidden) * (scroll.getVmax() - scroll.getVmin()));
            }
            focus.run();
        });
    }

    private static void shownWhile(Node node, ObservableBooleanValue shown) {
        node.visibleProperty().bind(shown);
        node.managedProperty().bind(node.visibleProperty());
    }

    private void bindCurrency() {
        currency.setConverter(new StringConverter<>() {
            @Override
            public String toString(Currency shown) {
                return shown == null
                        ? ""
                        : messages.get(
                                "workshopScreen.currency.item",
                                shown.getCurrencyCode(),
                                shown.getDisplayName(messages.locale()));
            }

            @Override
            public Currency fromString(String text) {
                throw new UnsupportedOperationException("The list is not editable");
            }
        });
        currency.getItems().setAll(WorkshopViewModel.currencies());
        currency.valueProperty().bindBidirectional(model.currencyProperty());
        // The list is long: a letter goes to the next code that starts with it.
        currency.addEventHandler(KeyEvent.KEY_TYPED, event -> {
            List<Currency> all = currency.getItems();
            int from = all.indexOf(currency.getValue()) + 1;
            IntStream.range(0, all.size())
                    .mapToObj(step -> all.get((from + step) % all.size()))
                    .filter(next -> next.getCurrencyCode().substring(0, 1).equalsIgnoreCase(event.getCharacter()))
                    .findFirst()
                    .ifPresent(currency::setValue);
        });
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

package com.twister.fx.javafx.dialog;

import com.twister.fx.javafx.concurrent.FxThread;
import com.twister.fx.javafx.error.LogLocation;
import com.twister.fx.javafx.error.OpenLogButton;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.View;
import com.twister.fx.javafx.view.ViewLoader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar.ButtonData;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import lombok.RequiredArgsConstructor;

/**
 * Modal windows over the active one. Texts are message keys. Each method waits until the user closes the window,
 * so call it on the FX thread and not from animation or layout.
 */
@RequiredArgsConstructor
public class Dialogs {

    private final FxMessages messages;
    private final ViewLoader views;
    private final ThemeManager themes;
    private final LogLocation log;
    // Outermost first.
    private final List<OpenModal> modals = new ArrayList<>();
    private boolean suspending;

    public void info(String key, Object... args) {
        FxThread.check();
        showAlert(AlertType.INFORMATION, "javafx.dialog.info.title", null, messages.get(key, args), okButton());
    }

    public void warning(String key, Object... args) {
        FxThread.check();
        showAlert(AlertType.WARNING, "javafx.dialog.warning.title", null, messages.get(key, args), okButton());
    }

    public void error(String key, Object... args) {
        FxThread.check();
        showAlert(AlertType.ERROR, "javafx.dialog.error.title", null, messages.get(key, args), closeButton());
    }

    /**
     * Asks before something that is hard to take back. The buttons name what they do, such as "Cancel the order" and
     * "Keep it": next to a question about cancelling, OK and Cancel can be read either way.
     *
     * @param doKey the message key of the button that does it
     * @param leaveKey the message key of the button that leaves everything as it is
     * @param args the arguments of the question
     * @return true only for the first button, false for the second and for closing the window
     */
    public boolean confirm(String key, String doKey, String leaveKey, Object... args) {
        FxThread.check();
        var ok = new ButtonType(messages.get(doKey), ButtonData.OK_DONE);
        var cancel = new ButtonType(messages.get(leaveKey), ButtonData.CANCEL_CLOSE);
        return showAlert(
                        AlertType.CONFIRMATION,
                        "javafx.dialog.confirm.title",
                        null,
                        messages.get(key, args),
                        ok,
                        cancel)
                .filter(ok::equals)
                .isPresent();
    }

    /**
     * Asks a question with a button for each answer, the first one being the default, and Cancel.
     *
     * @param answerKeys the message keys of the answers
     * @return the key of the chosen answer, empty for Cancel and for closing the window
     */
    public Optional<String> choose(String key, String... answerKeys) {
        FxThread.check();
        Map<ButtonType, String> answers = new LinkedHashMap<>();
        for (String answer : answerKeys) {
            answers.put(
                    new ButtonType(messages.get(answer), answers.isEmpty() ? ButtonData.OK_DONE : ButtonData.OTHER),
                    answer);
        }
        List<ButtonType> buttons = new ArrayList<>(answers.keySet());
        buttons.add(new ButtonType(messages.get("javafx.dialog.cancel"), ButtonData.CANCEL_CLOSE));
        return showAlert(
                        AlertType.CONFIRMATION,
                        "javafx.dialog.confirm.title",
                        null,
                        messages.get(key),
                        buttons.toArray(ButtonType[]::new))
                .map(answers::get);
    }

    /** The dialog for an error nobody handled. Technical details are in the log, whose folder it opens. */
    public void unexpectedError() {
        FxThread.check();
        boolean hasFile = log.file() != null;
        showAlert(
                AlertType.ERROR,
                "javafx.dialog.error.title",
                messages.get("javafx.dialog.unexpected.header"),
                hasFile
                        ? messages.get("javafx.dialog.unexpected.messageWithLog", log.file())
                        : messages.get("javafx.dialog.unexpected.message"),
                pane -> {
                    if (hasFile) {
                        OpenLogButton.addTo(pane, messages.get("javafx.log.open"), log);
                    }
                },
                closeButton());
    }

    /**
     * Shows a screen in a modal window, as large as its content needs; see {@link ContentFit}. A root with wrapped
     * texts needs a bounded width, a {@code maxWidth}, or the window takes the width of the longest text on one line.
     *
     * @param prepare receives the controller before the window opens, to pass parameters
     * @return the controller, to read the result from
     */
    public <C> C showModal(Class<C> controllerType, String titleKey, Consumer<? super C> prepare) {
        return showAndWait(controllerType, titleKey, prepare).controller();
    }

    /**
     * As {@link #showModal(Class, String, Consumer)}, with what follows the dialog. For a {@link SuspendableDialog}:
     * what follows is left out if the dialog was {@linkplain #discardSuspended discarded}, as somebody else is at the
     * screen then, and waits for the person if the dialog finished while it was suspended.
     *
     * @param onClosed receives the controller, to read the result from
     */
    public <C> void showModal(
            Class<C> controllerType, String titleKey, Consumer<? super C> prepare, Consumer<? super C> onClosed) {
        Closed<C> closed = showAndWait(controllerType, titleKey, prepare);
        if (!closed.discarded()) {
            onClosed.accept(closed.controller());
        }
    }

    private record Closed<C>(C controller, boolean discarded) {}

    private <C> Closed<C> showAndWait(Class<C> controllerType, String titleKey, Consumer<? super C> prepare) {
        FxThread.check();
        String title = messages.get(titleKey);
        View<C> view = views.load(controllerType);
        prepare.accept(view.controller());

        var stage = new Stage();
        var scene = new Scene(view.root());
        var activeWindow = ActiveWindow.find();
        activeWindow.ifPresentOrElse(
                owner -> {
                    stage.initOwner(owner);
                    stage.initStyle(StageStyle.UTILITY);
                    stage.initModality(Modality.WINDOW_MODAL);
                    if (owner.getScene() != null) {
                        scene.getStylesheets().setAll(owner.getScene().getStylesheets());
                    }
                },
                // An ownerless window needs a taskbar entry so it can be found behind other apps.
                () -> stage.initModality(Modality.APPLICATION_MODAL));
        themes.style(scene);
        stage.setTitle(title);
        stage.setScene(scene);
        ContentFit.keep(stage);
        var modal = new OpenModal(stage, view.controller());
        // An owner that is only suspended takes its dialogs along; one that closes ends them.
        Runnable ownerHides = () -> {
            if (suspending) {
                modal.hide();
            } else {
                closeFrom(modal);
            }
        };
        modals.add(modal);
        try {
            ActiveWindow.closingWith(activeWindow, ownerHides, () -> {
                modal.showAndWait();
                return view;
            });
        } finally {
            modals.remove(modal);
            // A node can be the root of one scene only, and a cached view comes back.
            scene.setRoot(new Region());
        }
        return new Closed<>(view.controller(), modal.isDiscarded());
    }

    /**
     * Takes every modal window off the screen, for example while the app is locked. Whoever opened a
     * {@link SuspendableDialog} keeps waiting for it until {@link #resume} or {@link #discardSuspended}; the other
     * windows close, and so does all that lies over one of them.
     */
    public void suspend() {
        FxThread.check();
        for (OpenModal modal : modals) {
            if (!modal.isSuspendable()) {
                break;
            }
            modal.suspend();
        }
        suspending = true;
        try {
            List.copyOf(modals).reversed().forEach(OpenModal::hide);
        } finally {
            suspending = false;
        }
    }

    /** Ends the modal with those over it, innermost first: a suspended window tells nobody that it closes. */
    private void closeFrom(OpenModal modal) {
        int from = modals.indexOf(modal);
        List<OpenModal> over = from < 0 ? List.of(modal) : List.copyOf(modals.subList(from, modals.size()));
        over.reversed().forEach(OpenModal::close);
    }

    /** Shows the suspended dialogs again, as they were. */
    public void resume() {
        FxThread.check();
        List.copyOf(modals).forEach(OpenModal::resume);
    }

    /** Ends the suspended dialogs for good: neither what was typed there nor what follows is for the next person. */
    public void discardSuspended() {
        FxThread.check();
        List.copyOf(modals).reversed().stream().filter(OpenModal::isSuspended).forEach(OpenModal::close);
    }

    private Optional<ButtonType> showAlert(
            AlertType type, String titleKey, String header, String text, ButtonType... buttons) {
        return showAlert(type, titleKey, header, text, pane -> {}, buttons);
    }

    private Optional<ButtonType> showAlert(
            AlertType type,
            String titleKey,
            String header,
            String text,
            Consumer<DialogPane> prepare,
            ButtonType... buttons) {
        var alert = new Alert(type, text, buttons);
        alert.setTitle(messages.get(titleKey));
        alert.setHeaderText(header);
        var pane = alert.getDialogPane();
        pane.setMinHeight(Region.USE_PREF_SIZE); // otherwise long translations are cut off
        prepare.accept(pane);
        for (ButtonType button : pane.getButtonTypes()) {
            ((Button) pane.lookupButton(button)).setMinWidth(Region.USE_PREF_SIZE);
        }
        var activeWindow = ActiveWindow.find();
        activeWindow.ifPresent(owner -> {
            alert.initOwner(owner);
            alert.initStyle(StageStyle.UTILITY);
            if (owner.getScene() != null) {
                pane.getStylesheets().addAll(owner.getScene().getStylesheets());
            }
        });
        themes.stylesheets().stream()
                .filter(stylesheet -> !pane.getStylesheets().contains(stylesheet))
                .forEach(pane.getStylesheets()::add);
        return ActiveWindow.closingWith(activeWindow, alert::close, alert::showAndWait);
    }

    // Own button types: the texts of the built-in ones follow the JVM locale, not the selected language.
    private ButtonType okButton() {
        return new ButtonType(messages.get("javafx.dialog.ok"), ButtonData.OK_DONE);
    }

    private ButtonType closeButton() {
        return new ButtonType(messages.get("javafx.dialog.close"), ButtonData.CANCEL_CLOSE);
    }
}

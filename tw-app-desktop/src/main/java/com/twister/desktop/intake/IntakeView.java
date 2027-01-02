package com.twister.desktop.intake;

import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.print.PrintPreview;
import com.twister.desktop.shared.ui.DateFields;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.LocalizedDates;
import com.twister.desktop.vehicle.TypeAndBrandFields;
import com.twister.desktop.vehicle.VehicleTypeNames;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderId;
import com.twister.domain.vehicle.VehicleId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.navigation.UnsavedInput;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.customer.CustomerMatch;
import com.twister.workflow.customer.CustomerMatch.OwnedVehicle;
import com.twister.workflow.vehicle.VehicleTypeChoice;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.animation.PauseTransition;
import javafx.beans.binding.Bindings;
import javafx.beans.value.ObservableValue;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/** The intake screen of the front desk; see {@link IntakeViewModel}. */
@FxView
public class IntakeView implements UnsavedInput {

    // Long enough to skip the searches of a number typed digit by digit, short enough to feel immediate.
    private static final Duration SEARCH_PAUSE = Duration.millis(250);
    private static final double MATCH_HEIGHT = 52;
    private static final int MATCHES_SHOWN = 5;
    private static final KeyCombination ACCEPT = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN);

    private final IntakeViewModel model;
    private final FxMessages messages;
    private final Navigator navigator;
    private final PrintPreview printPreview;
    private final LocalizedDates dates;

    @FXML
    private VBox root;

    @FXML
    private VBox form;

    @FXML
    private VBox customerSearch;

    @FXML
    private Label customerTitle;

    @FXML
    private TextField query;

    @FXML
    private Label nobodyFound;

    @FXML
    private ListView<CustomerMatch> matches;

    @FXML
    private Label matchesHint;

    @FXML
    private VBox newCustomer;

    @FXML
    private Label surnameLabel;

    @FXML
    private Label nameLabel;

    @FXML
    private Label patronymicLabel;

    @FXML
    private Label phoneLabel;

    @FXML
    private Label emailLabel;

    @FXML
    private TextField surname;

    @FXML
    private TextField name;

    @FXML
    private TextField patronymic;

    @FXML
    private TextField phone;

    @FXML
    private TextField email;

    @FXML
    private Label customerError;

    @FXML
    private Button saveCustomer;

    @FXML
    private Label customerNeeded;

    @FXML
    private HBox customerCard;

    @FXML
    private Label customerName;

    @FXML
    private Label customerContacts;

    @FXML
    private Label customerVisits;

    @FXML
    private HBox vehicleStep;

    @FXML
    private Label vehicleTitle;

    @FXML
    private Label vehicleWaits;

    @FXML
    private FlowPane vehicles;

    @FXML
    private VBox newVehicle;

    @FXML
    private Label vehicleNameLabel;

    @FXML
    private Label vehicleTypeLabel;

    @FXML
    private Label vehicleBrandLabel;

    @FXML
    private Label vehicleModelLabel;

    @FXML
    private Label vehicleYearLabel;

    @FXML
    private Label vehicleSerialNumberLabel;

    @FXML
    private Label vehicleColourLabel;

    @FXML
    private Label vehicleNameRepeated;

    @FXML
    private TextField vehicleName;

    @FXML
    private ComboBox<VehicleTypeChoice> vehicleType;

    @FXML
    private ComboBox<String> vehicleBrand;

    @FXML
    private TextField vehicleModel;

    @FXML
    private TextField vehicleYear;

    @FXML
    private TextField vehicleSerialNumber;

    @FXML
    private TextField vehicleColour;

    @FXML
    private Label vehicleError;

    @FXML
    private Button saveVehicle;

    @FXML
    private Label vehicleNeeded;

    @FXML
    private Label complaintLabel;

    @FXML
    private Label dueLabel;

    @FXML
    private TextArea complaint;

    @FXML
    private Label conditionLabel;

    @FXML
    private TextArea condition;

    @FXML
    private Label itemsLeftLabel;

    @FXML
    private TextArea itemsLeft;

    @FXML
    private HBox dueRow;

    @FXML
    private DatePicker dueDate;

    @FXML
    private Label dueWeekday;

    @FXML
    private Label error;

    @FXML
    private Label acceptNeeded;

    @FXML
    private Button accept;

    @FXML
    private VBox result;

    @FXML
    private Label orderNumber;

    @FXML
    private Button openOrder;

    private final ToggleGroup vehicleChoice = new ToggleGroup();
    // The order whose receipt went to the printer from here.
    private OrderId printed;

    public IntakeView(
            IntakeViewModel model, FxMessages messages, Navigator navigator, PrintPreview printPreview, Clock clock) {
        this.model = model;
        this.messages = messages;
        this.navigator = navigator;
        this.printPreview = printPreview;
        dates = new LocalizedDates(messages.locale(), clock);
    }

    @FXML
    void initialize() {
        bindCustomer();
        bindVehicle();
        bindComplaintAndDueDate();
        // Problems of the complaint, the notes or the due date show beside the field; the rest concern the order as a
        // whole.
        var fields = new FormFields(messages, error, model.errorKeyProperty(), this::acceptField);
        fields.field(complaintLabel, complaint);
        fields.field(conditionLabel, condition);
        fields.field(itemsLeftLabel, itemsLeft);
        fields.field(dueLabel, dueDate, dueRow, dueDate.valueProperty());
        fields.required(customerTitle);
        fields.required(vehicleTitle);
        fields.required(complaintLabel);
        fields.required(dueLabel);
        accept.disableProperty().bind(model.canAccept().not());
        fields.stillNeeded(accept, acceptNeeded, model.missingFieldsProperty());
        root.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (ACCEPT.match(event)) {
                event.consume();
                accept();
            }
        });
        var accepted = model.acceptedProperty();
        showWhen(result, accepted.isNotNull());
        showWhen(form, accepted.isNull());
        orderNumber
                .textProperty()
                .bind(Bindings.createStringBinding(
                        () -> accepted.get() == null
                                ? ""
                                : accepted.get().number().toString(),
                        accepted));
        model.load();
    }

    /** Starts with this customer picked, and their vehicle if one is given. */
    public void startFor(CustomerId customer, VehicleId vehicle) {
        model.startFor(customer, vehicle);
    }

    /** A new order asked for while this screen is shown; see {@link IntakeViewModel#startAnother()}. */
    public void startAnother() {
        if (model.startAnother()) {
            query.requestFocus();
        }
    }

    @Override
    public boolean hasUnsavedInput() {
        return model.hasUnsavedInput();
    }

    // Nothing to go back to cannot happen today: the intake is only opened over another screen.
    @FXML
    void back() {
        navigator.back();
    }

    private void bindCustomer() {
        query.textProperty().bindBidirectional(model.queryProperty());
        var pause = new PauseTransition(SEARCH_PAUSE);
        pause.setOnFinished(event -> model.search());
        query.textProperty().addListener((observable, before, now) -> pause.playFromStart());
        matches.setItems(model.matches());
        matches.setCellFactory(list -> new MatchCell());
        // As high as its rows, so that one match does not push the vehicle step down; more than a few scroll.
        matches.setFixedCellSize(MATCH_HEIGHT);
        matches.prefHeightProperty()
                .bind(Bindings.createDoubleBinding(
                        () -> Math.min(model.matches().size(), MATCHES_SHOWN) * MATCH_HEIGHT + 2, model.matches()));
        matches.minHeightProperty().bind(matches.prefHeightProperty());
        matches.setOnMouseClicked(event -> chooseSelectedMatch());
        matches.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                chooseSelectedMatch();
            }
        });
        query.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.DOWN && model.matchesAreCurrent()) {
                matches.requestFocus();
                matches.getSelectionModel().selectFirst();
            }
        });

        var customerForm = model.newCustomer();
        var chosen = model.customerProperty();
        showWhen(customerSearch, chosen.isNull().and(customerForm.openProperty().not()));
        showWhen(nobodyFound, model.nobodyFoundProperty());
        showWhen(matches, Bindings.isNotEmpty(model.matches()));
        showWhen(matchesHint, Bindings.isNotEmpty(model.matches()));
        showWhen(newCustomer, customerForm.openProperty());
        showWhen(customerCard, chosen.isNotNull());
        surname.textProperty().bindBidirectional(customerForm.surnameProperty());
        name.textProperty().bindBidirectional(customerForm.nameProperty());
        patronymic.textProperty().bindBidirectional(customerForm.patronymicProperty());
        phone.textProperty().bindBidirectional(customerForm.phoneProperty());
        email.textProperty().bindBidirectional(customerForm.emailProperty());
        var fields = new FormFields(messages, customerError, customerForm.errorKeyProperty(), this::customerField);
        fields.field(surnameLabel, surname);
        fields.field(nameLabel, name);
        fields.field(patronymicLabel, patronymic);
        fields.field(phoneLabel, phone);
        fields.field(emailLabel, email);
        fields.required(surnameLabel);
        fields.required(nameLabel);
        fields.required(phoneLabel);
        fields.submit(saveCustomer, customerNeeded, customerForm.missingFieldsProperty(), customerForm.busyProperty());

        chosen.addListener((observable, before, customer) -> showCustomer(customer));
    }

    private Node acceptField(String key) {
        return switch (IntakeViewModel.fieldOf(key)) {
            case "complaint" -> complaint;
            case "condition" -> condition;
            case "itemsLeft" -> itemsLeft;
            case "dueDate" -> dueDate;
            case null, default -> null;
        };
    }

    private Node customerField(String key) {
        String field = NewCustomerForm.fieldOf(key);
        return switch (field) {
            case "surname" -> surname;
            case "name" -> name;
            case "patronymic" -> patronymic;
            case "phone" -> phone;
            case "email" -> email;
            case null, default -> null;
        };
    }

    private void showCustomer(CustomerMatch customer) {
        if (customer == null) {
            customerName.setText("");
            customerContacts.setText("");
            customerVisits.setText("");
            return;
        }
        customerName.setText(customer.fullName());
        customerContacts.setText(joined(customer.phone(), customer.email()));
        customerVisits.setText(visits(customer));
    }

    private void bindVehicle() {
        var chosen = model.customerProperty();
        vehicleStep.disableProperty().bind(chosen.isNull());
        showWhen(vehicleWaits, chosen.isNull());
        var vehicleForm = model.newVehicle();
        showWhen(vehicles, chosen.isNotNull().and(vehicleForm.openProperty().not()));
        showWhen(newVehicle, vehicleForm.openProperty());
        vehicleName.textProperty().bindBidirectional(vehicleForm.nameProperty());
        TypeAndBrandFields.bind(vehicleType, vehicleBrand, vehicleForm.typeAndBrand(), messages);
        vehicleModel.textProperty().bindBidirectional(vehicleForm.modelProperty());
        vehicleYear.textProperty().bindBidirectional(vehicleForm.yearProperty());
        vehicleSerialNumber.textProperty().bindBidirectional(vehicleForm.serialNumberProperty());
        vehicleColour.textProperty().bindBidirectional(vehicleForm.colourProperty());
        vehicleNameRepeated.visibleProperty().bind(vehicleForm.nameRepeatedProperty());
        vehicleNameRepeated.managedProperty().bind(vehicleNameRepeated.visibleProperty());
        var fields = new FormFields(messages, vehicleError, vehicleForm.errorKeyProperty(), this::vehicleField);
        fields.field(vehicleNameLabel, vehicleName);
        fields.field(vehicleTypeLabel, vehicleType, vehicleType.valueProperty());
        fields.field(vehicleBrandLabel, vehicleBrand, vehicleForm.typeAndBrand().brandNameProperty());
        fields.field(vehicleModelLabel, vehicleModel);
        fields.field(vehicleYearLabel, vehicleYear);
        fields.field(vehicleSerialNumberLabel, vehicleSerialNumber);
        fields.field(vehicleColourLabel, vehicleColour);
        fields.required(vehicleTypeLabel);
        fields.required(vehicleNameLabel);
        fields.submit(saveVehicle, vehicleNeeded, vehicleForm.missingFieldsProperty(), vehicleForm.busyProperty());

        model.vehicles().addListener((ListChangeListener<OwnedVehicle>) change -> showVehicles());
        model.vehicleProperty().addListener((observable, before, now) -> markVehicle(now));
        vehicleChoice.selectedToggleProperty().addListener((observable, before, now) -> {
            if (now != null) {
                model.vehicleProperty().set((OwnedVehicle) now.getUserData());
            }
        });
        showVehicles();
    }

    private Node vehicleField(String key) {
        return switch (key) {
            case String value when value.startsWith("vehicle.name.") -> vehicleName;
            case String value when value.startsWith("vehicleBrand.name.") -> vehicleBrand;
            case "intake.vehicle.year.invalid" -> vehicleYear;
            case "vehicle.model.tooLong" -> vehicleModel;
            case "vehicle.serialNumber.tooLong" -> vehicleSerialNumber;
            case "vehicle.colour.tooLong" -> vehicleColour;
            default -> null;
        };
    }

    private void showVehicles() {
        vehicleChoice.getToggles().clear();
        List<Node> tiles = new ArrayList<>();
        for (OwnedVehicle owned : model.vehicles()) {
            var details = new Label(joined(
                    VehicleTypeNames.of(owned.type(), messages),
                    owned.brand(),
                    owned.model(),
                    owned.colour(),
                    owned.serialNumber()));
            details.getStyleClass().add("tw-intake-hint");
            var title = new Label(owned.name());
            title.getStyleClass().add("tw-intake-strong");
            var tile = new ToggleButton(null, new VBox(2, title, details));
            tile.getStyleClass().add("tw-intake-vehicle");
            tile.setUserData(owned);
            tile.setToggleGroup(vehicleChoice);
            // A tile cannot be switched off: the desk picks another one instead.
            tile.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> {
                if (tile.isSelected()) {
                    event.consume();
                }
            });
            tiles.add(tile);
        }
        var add = new Button(messages.get("intake.vehicle.add"), new FontIcon(Feather.PLUS));
        add.setOnAction(event -> model.openNewVehicle());
        tiles.add(add);
        vehicles.getChildren().setAll(tiles);
        markVehicle(model.vehicleProperty().get());
    }

    private void markVehicle(OwnedVehicle chosen) {
        vehicleChoice.getToggles().forEach(toggle -> {
            if (Objects.equals(toggle.getUserData(), chosen)) {
                toggle.setSelected(true);
            }
        });
        if (chosen == null) {
            vehicleChoice.selectToggle(null);
        }
    }

    private void bindComplaintAndDueDate() {
        complaint.textProperty().bindBidirectional(model.complaintProperty());
        condition.textProperty().bindBidirectional(model.conditionProperty());
        itemsLeft.textProperty().bindBidirectional(model.itemsLeftProperty());
        dueDate.valueProperty().bindBidirectional(model.dueDateProperty());
        DateFields.bind(dueDate, dates, model.errorKeyProperty());
        model.dueDateTypedProperty()
                .bind(dueDate.getEditor()
                        .textProperty()
                        .map(text -> dates.parse(text).isPresent())
                        .orElse(false));
        dueDate.setDayCellFactory(picker -> new DateCell() {
            @Override
            public void updateItem(LocalDate day, boolean empty) {
                super.updateItem(day, empty);
                setDisable(empty || day.isBefore(model.today()));
            }
        });
        dueWeekday
                .textProperty()
                .bind(Bindings.createStringBinding(
                        () -> model.dueDateProperty().get() == null
                                ? ""
                                : model.dueDateProperty()
                                        .get()
                                        .getDayOfWeek()
                                        .getDisplayName(TextStyle.FULL_STANDALONE, messages.locale()),
                        model.dueDateProperty()));
    }

    private String visits(CustomerMatch customer) {
        String orders = messages.get("intake.match.orders", customer.orderCount());
        LocalDate last = model.lastVisitDay(customer);
        return last == null ? orders : joined(orders, messages.get("intake.match.lastVisit", dates.format(last)));
    }

    private void chooseSelectedMatch() {
        model.chooseMatch(matches.getSelectionModel().getSelectedItem());
    }

    @FXML
    void openNewCustomer() {
        model.openNewCustomer();
        (model.newCustomer().phoneProperty().get().isEmpty() ? phone : surname).requestFocus();
    }

    @FXML
    void saveNewCustomer() {
        model.saveNewCustomer();
    }

    @FXML
    void cancelNewCustomer() {
        model.newCustomer().cancel();
    }

    @FXML
    void changeCustomer() {
        model.changeCustomer();
        query.requestFocus();
    }

    @FXML
    void saveNewVehicle() {
        model.saveNewVehicle();
    }

    @FXML
    void cancelNewVehicle() {
        model.newVehicle().cancel();
    }

    @FXML
    void dueIn2() {
        model.dueInDays(2);
    }

    @FXML
    void dueIn4() {
        model.dueInDays(4);
    }

    @FXML
    void dueIn7() {
        model.dueInDays(7);
    }

    @FXML
    void accept() {
        // The shortcut leaves the focus in the picker, which then has not read what was typed.
        dueDate.commitValue();
        model.accept();
    }

    @FXML
    void openOrder() {
        var accepted = model.acceptedProperty().get();
        if (accepted != null) {
            navigator.open(OrderCardView.class, card -> card.show(accepted.id()));
        }
    }

    // Whoever may accept an order may also view it (tw-docs/adr/0010), so the button needs no check of its own.
    @FXML
    void print() {
        var accepted = model.acceptedProperty().get();
        if (accepted != null) {
            // The order may have changed since the first print, so the next one says that it is not the same paper.
            if (accepted.id().equals(printed)) {
                printPreview.openAgain(accepted.id());
            } else if (printPreview.open(accepted.id())) {
                printed = accepted.id();
            }
        }
    }

    @FXML
    void newIntake() {
        model.newIntake();
        query.requestFocus();
    }

    private static void showWhen(Node node, ObservableValue<Boolean> condition) {
        node.visibleProperty().bind(condition);
        node.managedProperty().bind(node.visibleProperty());
    }

    private static String joined(String... parts) {
        return Stream.of(parts).filter(part -> part != null && !part.isBlank()).collect(Collectors.joining(" · "));
    }

    /** A customer of the search: who, how to reach them and how often they came. */
    private final class MatchCell extends ListCell<CustomerMatch> {

        @Override
        protected void updateItem(CustomerMatch match, boolean empty) {
            super.updateItem(match, empty);
            if (empty || match == null) {
                setGraphic(null);
                return;
            }
            var title = new Label(match.fullName());
            title.getStyleClass().add("tw-intake-strong");
            var phoneLabel = new Label(match.phone());
            phoneLabel.getStyleClass().add("tw-num");
            var details = new Label(joined(
                    messages.get("intake.match.vehicles", match.vehicles().size()), visits(match)));
            details.getStyleClass().add("tw-intake-hint");
            setGraphic(new VBox(2, new HBox(12, title, phoneLabel), details));
        }
    }
}

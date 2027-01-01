package com.twister.desktop.order.card;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.order.AddWorkItem;
import com.twister.workflow.order.AddWorkItemHandler;
import com.twister.workflow.order.ProposeExtraWork;
import com.twister.workflow.order.ProposeExtraWorkHandler;
import com.twister.workflow.reference.ListServiceTypes;
import com.twister.workflow.reference.ListServiceTypesHandler;
import com.twister.workflow.reference.ServiceTypeRow;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.stock.ListSpares;
import com.twister.workflow.stock.ListSparesHandler;
import com.twister.workflow.stock.SpareRow;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.ToLongFunction;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Adds a job to the estimate during the diagnosis, or proposes extra work found during the repair, as the {@link Mode}
 * the card chose says. Picking a service fills the labour from the price list and adding a spare fills its unit price;
 * staff may change both, and the item keeps them from then on. An empty price list or spares catalogue shows how to
 * fill it: the owner creates a service or a spare from here, the others learn who does.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class WorkItemDialogViewModel {

    /** What the new item is: the card decides it from the order's status when it opens the dialog. */
    public enum Mode {
        /** A job of the estimate, during the diagnosis. */
        ESTIMATE,
        /** Extra work found during the repair; the customer approves it unless it is below the no-call threshold. */
        EXTRA_WORK
    }

    // The pick lists are older than the owner's change.
    private static final Set<String> RETIRED = Set.of("serviceType.retired", "spare.retired");

    private final ListServiceTypesHandler services;
    private final ListSparesHandler spares;
    private final AddWorkItemHandler add;
    private final ProposeExtraWorkHandler propose;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Background background;
    private final Locale locale;

    private final ObservableList<ServiceTypeRow> serviceChoices = FXCollections.observableArrayList();
    private final ObservableList<SpareRow> spareChoices = FXCollections.observableArrayList();
    private final ObjectProperty<ServiceTypeRow> service = new SimpleObjectProperty<>();
    private final ObjectProperty<SpareRow> spare = new SimpleObjectProperty<>();
    private final ReadOnlyBooleanWrapper servicesEmpty = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper sparesEmpty = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper mayCreateService = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper mayCreateSpare = new ReadOnlyBooleanWrapper();
    private final StringProperty labour = new SimpleStringProperty("");
    private final ObservableList<PartDraft> parts = FXCollections.observableArrayList();
    private final ReadOnlyObjectWrapper<Money> labourTotal = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<Money> partsTotal = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyObjectWrapper<Money> total = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyStringWrapper totalHintKey = new ReadOnlyStringWrapper();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private final Operation saving;
    private final BooleanBinding saveBlocked;
    private Consumer<WorkItemId> onSaved = item -> {};
    private Runnable onChangedMeanwhile = () -> {};
    private OrderId orderId;
    private Mode mode = Mode.ESTIMATE;
    private WorkItemId added;

    public WorkItemDialogViewModel(
            ListServiceTypesHandler services,
            ListSparesHandler spares,
            AddWorkItemHandler add,
            ProposeExtraWorkHandler propose,
            CurrentActor actor,
            AccessPolicy access,
            Background background,
            FxMessages messages) {
        this.services = services;
        this.spares = spares;
        this.add = add;
        this.propose = propose;
        this.actor = actor;
        this.access = access;
        this.background = background;
        saving = new Operation(background);
        saveBlocked = saving.runningProperty().or(servicesEmpty);
        this.locale = messages.locale();
        service.addListener((observable, before, picked) -> {
            // A service without a price leaves the labour to be typed, not the one of the service picked before.
            if (picked != null) {
                labour.set(picked.price() == null ? "" : MoneyFormat.format(picked.price(), locale));
            }
            recount();
        });
        labour.addListener((observable, before, now) -> recount());
        parts.addListener((ListChangeListener<PartDraft>) change -> {
            while (change.next()) {
                change.getAddedSubList()
                        .forEach(part -> part.totalProperty().addListener((observable, before, now) -> recount()));
            }
            recount();
        });
        recount();
    }

    /** The order the item is added to, and whether it is a job of the estimate or extra work. */
    public void prepare(OrderId id, Mode chosen) {
        orderId = id;
        mode = chosen;
    }

    /** Loads the price list and the spares to pick from. */
    public void load() {
        reloadChoices(null, null);
    }

    /**
     * Loads the price list and the spares again, as after a service or a spare was created from the empty state, and
     * picks the ones with these ids; {@code null} keeps the pick as it is.
     */
    public void reloadChoices(Long selectService, Long selectSpare) {
        background.run(
                () -> new Choices(
                        services.handle(new ListServiceTypes("")),
                        spares.handle(new ListSpares("")),
                        access.allows(actor.current(), Permission.REFERENCES_MANAGE)),
                loaded -> {
                    serviceChoices.setAll(loaded.services());
                    spareChoices.setAll(loaded.spares());
                    // The same permission guards adding services and spares, so both follow it.
                    mayCreateService.set(loaded.mayManageReferences());
                    mayCreateSpare.set(loaded.mayManageReferences());
                    servicesEmpty.set(loaded.services().isEmpty());
                    sparesEmpty.set(loaded.spares().isEmpty());
                    pick(service, loaded.services(), selectService, ServiceTypeRow::id);
                    pick(spare, loaded.spares(), selectSpare, SpareRow::id);
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    private static <T> void pick(ObjectProperty<T> picked, List<T> rows, Long id, ToLongFunction<T> idOf) {
        if (id == null) {
            return;
        }
        rows.stream().filter(row -> idOf.applyAsLong(row) == id).findFirst().ifPresent(picked::set);
    }

    /** Adds the spare as a new part line, or one more of it if it is on the item already. */
    public void addPart(SpareRow spare) {
        if (spare == null) {
            return;
        }
        parts.stream()
                .filter(part -> part.spare().id() == spare.id())
                .findFirst()
                .ifPresentOrElse(PartDraft::addOne, () -> parts.add(new PartDraft(spare, locale)));
    }

    public void removePart(PartDraft part) {
        parts.remove(part);
    }

    /**
     * Stores the item once: while the use case runs, and after it succeeded, saving again does nothing, so one click
     * makes one item.
     */
    public void save() {
        if (saving.isRunning() || saved.get()) {
            return;
        }
        if (service.get() == null) {
            errorKey.set("workItemDialog.service.missing");
            return;
        }
        Optional<Money> labourPrice = MoneyFormat.parse(labour.get(), locale);
        if (labourPrice.isEmpty()) {
            errorKey.set("money.invalid");
            return;
        }
        if (parts.stream().anyMatch(part -> part.count().isEmpty())) {
            errorKey.set("workItemDialog.quantity.invalid");
            return;
        }
        if (parts.stream().anyMatch(part -> part.price().isEmpty())) {
            errorKey.set("money.invalid");
            return;
        }
        // Each amount is fine here, so only their sum does not fit; the order checks it with its other work.
        if (total.get() == null) {
            errorKey.set("money.tooLarge");
            return;
        }
        List<PartLine> lines = parts.stream().map(PartDraft::line).toList();
        long serviceTypeId = service.get().id();
        Money labourAmount = labourPrice.get();
        OrderId id = orderId;
        // No fallback from one to the other: if the order left the repair meanwhile, the refusal says so.
        Mode chosen = mode;
        saving.run(
                () -> chosen == Mode.EXTRA_WORK
                        ? propose.handle(new ProposeExtraWork(id, serviceTypeId, labourAmount, lines))
                        : add.handle(new AddWorkItem(id, serviceTypeId, labourAmount, lines)),
                item -> {
                    added = item;
                    errorKey.set(null);
                    saved.set(true);
                    onSaved.accept(item);
                },
                refused -> {
                    errorKey.set(refused.messageKey());
                    // The typed item stays for another try; the card behind shows the order as it is now.
                    if ("order.stale".equals(refused.messageKey())) {
                        onChangedMeanwhile.run();
                    }
                    if (RETIRED.contains(refused.messageKey())) {
                        load();
                    }
                });
    }

    /**
     * Called with the stored item once the use case succeeded, even if the window was closed meanwhile, so that the
     * card reads the order again.
     */
    public void whenSaved(Consumer<WorkItemId> action) {
        onSaved = Objects.requireNonNull(action, "action");
    }

    /** Called when a save was refused because someone else saved the order first. */
    public void whenChangedMeanwhile(Runnable action) {
        onChangedMeanwhile = Objects.requireNonNull(action, "action");
    }

    /** Whether the item is being stored now; the window keeps open and its buttons wait. */
    public ReadOnlyBooleanProperty busyProperty() {
        return saving.runningProperty();
    }

    /** Whether saving is out of reach: while the item is being stored, or while the price list has nothing to pick. */
    public ObservableBooleanValue saveBlocked() {
        return saveBlocked;
    }

    public Mode mode() {
        return mode;
    }

    /** The item stored by {@link #save()}, {@code null} until then. */
    public WorkItemId added() {
        return added;
    }

    public ObservableList<ServiceTypeRow> serviceChoices() {
        return serviceChoices;
    }

    public ObservableList<SpareRow> spareChoices() {
        return spareChoices;
    }

    /** The spare picked to add as a part next. */
    public ObjectProperty<SpareRow> spareProperty() {
        return spare;
    }

    /** Whether the price list turned out empty; {@code false} until the first load finished. */
    public ReadOnlyBooleanProperty servicesEmptyProperty() {
        return servicesEmpty.getReadOnlyProperty();
    }

    /** Whether the spares catalogue turned out empty; {@code false} until the first load finished. */
    public ReadOnlyBooleanProperty sparesEmptyProperty() {
        return sparesEmpty.getReadOnlyProperty();
    }

    /** Whether the signed-in person may add a service to the price list, known after the first load. */
    public ReadOnlyBooleanProperty mayCreateServiceProperty() {
        return mayCreateService.getReadOnlyProperty();
    }

    /** Whether the signed-in person may add a spare to the catalogue, known after the first load. */
    public ReadOnlyBooleanProperty mayCreateSpareProperty() {
        return mayCreateSpare.getReadOnlyProperty();
    }

    /** The service picked from the price list. */
    public ObjectProperty<ServiceTypeRow> serviceProperty() {
        return service;
    }

    /** The labour price as typed. */
    public StringProperty labourProperty() {
        return labour;
    }

    public ObservableList<PartDraft> parts() {
        return parts;
    }

    public ReadOnlyObjectProperty<Money> labourTotalProperty() {
        return labourTotal.getReadOnlyProperty();
    }

    public ReadOnlyObjectProperty<Money> partsTotalProperty() {
        return partsTotal.getReadOnlyProperty();
    }

    public ReadOnlyObjectProperty<Money> totalProperty() {
        return total.getReadOnlyProperty();
    }

    public ReadOnlyStringProperty totalHintKeyProperty() {
        return totalHintKey.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Becomes true once the item is added; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }

    private void recount() {
        if (service.get() == null) {
            labourTotal.set(null);
            partsTotal.set(null);
            total.set(null);
            totalHintKey.set("workItemDialog.total.hint.service");
            return;
        }
        Money labourAmount = MoneyFormat.parse(labour.get(), locale).orElse(null);
        Money partsAmount = sumParts();
        Money itemAmount = labourAmount == null || partsAmount == null ? null : plus(labourAmount, partsAmount);
        labourTotal.set(labourAmount);
        partsTotal.set(partsAmount);
        total.set(itemAmount);
        totalHintKey.set(itemAmount == null ? "workItemDialog.total.hint.invalid" : null);
    }

    private Money sumParts() {
        Money sum = Money.ZERO;
        for (PartDraft part : parts) {
            Money line = part.totalProperty().get();
            sum = line == null ? null : plus(sum, line);
            if (sum == null) {
                return null;
            }
        }
        return sum;
    }

    /** The sum, {@code null} when it is too large for {@link Money}: such an amount is no valid total either. */
    private static Money plus(Money left, Money right) {
        try {
            return left.plus(right);
        } catch (ArithmeticException tooLarge) {
            return null;
        }
    }

    private record Choices(List<ServiceTypeRow> services, List<SpareRow> spares, boolean mayManageReferences) {}
}

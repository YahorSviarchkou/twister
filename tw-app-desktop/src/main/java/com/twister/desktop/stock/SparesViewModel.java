package com.twister.desktop.stock;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.EmptyList;
import com.twister.desktop.shared.Operation;
import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.stock.ListSpares;
import com.twister.workflow.stock.ListSparesHandler;
import com.twister.workflow.stock.RetireSpare;
import com.twister.workflow.stock.RetireSpareHandler;
import com.twister.workflow.stock.SpareRow;
import java.util.List;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** The spares with their prices and stock: everybody searches them, the owner adds and changes them. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class SparesViewModel {

    private final ListSparesHandler list;
    private final RetireSpareHandler retire;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Background background;

    private final ObservableList<SpareRow> spares = FXCollections.observableArrayList();
    private final ObjectProperty<SpareRow> selected = new SimpleObjectProperty<>();
    private final StringProperty query = new SimpleStringProperty("");
    private final BooleanProperty withRetired = new SimpleBooleanProperty();
    private final ReadOnlyBooleanWrapper mayManage = new ReadOnlyBooleanWrapper();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final StringProperty doneKey = new SimpleStringProperty();
    private final ReadOnlyObjectWrapper<EmptyList> empty = new ReadOnlyObjectWrapper<>();
    private final Operation retiring;
    // Searches run in parallel as the user types; only the answer to the latest one is shown.
    private int latestLoad;

    public SparesViewModel(
            ListSparesHandler list,
            RetireSpareHandler retire,
            CurrentActor actor,
            AccessPolicy access,
            Background background) {
        this.list = list;
        this.retire = retire;
        this.actor = actor;
        this.access = access;
        this.background = background;
        retiring = new Operation(background);
        query.addListener((observable, before, now) -> load());
        withRetired.addListener((observable, before, now) -> load());
    }

    public void load() {
        int load = ++latestLoad;
        String text = query.get();
        boolean all = withRetired.get();
        errorKey.set(null);
        background.run(
                () -> new Loaded(
                        text,
                        list.handle(new ListSpares(text, all)),
                        access.allows(actor.current(), Permission.REFERENCES_MANAGE)),
                loaded -> {
                    if (load == latestLoad) {
                        show(loaded);
                    }
                },
                refused -> {
                    if (load == latestLoad) {
                        errorKey.set(refused.messageKey());
                    }
                });
    }

    /** After the dialog saved a spare: tells so and shows the list as stored. */
    public void saved() {
        doneKey.set(null);
        doneKey.set("spares.saved");
        load();
    }

    /**
     * After the dialog was closed without saving a change. It may have been refused because its data was out of date, so
     * the list is read again: otherwise the dialog would open with the same old data.
     */
    public void changeGivenUp() {
        load();
    }

    /** Takes the selected spare out of what staff pick from, or offers it again. */
    public void retireOrRestore() {
        SpareRow spare = selected.get();
        if (spare == null) {
            return;
        }
        boolean retired = !spare.retired();
        retiring.run(
                () -> {
                    retire.handle(new RetireSpare(spare.id(), retired));
                    return retired;
                },
                done -> {
                    doneKey.set(null);
                    doneKey.set(done ? "spares.retired" : "spares.restored");
                    load();
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    /** Empties the search, which shows the whole list again. */
    public void clearSearch() {
        query.set("");
    }

    private void show(Loaded loaded) {
        mayManage.set(loaded.mayManage());
        String searched = loaded.query() == null ? "" : loaded.query().strip();
        empty.set(
                !loaded.spares().isEmpty()
                        ? null
                        : searched.isEmpty() ? EmptyList.NOTHING_YET : EmptyList.notFound(searched));
        SpareRow before = selected.get();
        spares.setAll(loaded.spares());
        selected.set(
                before == null
                        ? null
                        : loaded.spares().stream()
                                .filter(spare -> spare.id() == before.id())
                                .findFirst()
                                .orElse(null));
    }

    public ObservableList<SpareRow> spares() {
        return spares;
    }

    public ObjectProperty<SpareRow> selectedProperty() {
        return selected;
    }

    public BooleanBinding nothingSelected() {
        return selected.isNull();
    }

    /** Words to look for in the name, type, brand, model or SKU; the list follows each change. */
    public StringProperty queryProperty() {
        return query;
    }

    /** Whether spares no longer offered are listed too. */
    public BooleanProperty withRetiredProperty() {
        return withRetired;
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return retiring.runningProperty();
    }

    /** Whether the signed-in person may add and change spares, known after the first load. */
    public ReadOnlyBooleanProperty mayManageProperty() {
        return mayManage.getReadOnlyProperty();
    }

    /** Why the list is empty, {@code null} while it has rows or before the first load. */
    public ReadOnlyObjectProperty<EmptyList> emptyProperty() {
        return empty.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The message key of the last success, set again for each one. */
    public StringProperty doneKeyProperty() {
        return doneKey;
    }

    private record Loaded(String query, List<SpareRow> spares, boolean mayManage) {}
}

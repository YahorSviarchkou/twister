package com.twister.desktop.reference;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.EmptyList;
import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.reference.ListServiceTypes;
import com.twister.workflow.reference.ListServiceTypesHandler;
import com.twister.workflow.reference.ServiceTypeRow;
import com.twister.workflow.shared.CurrentActor;
import java.util.List;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** The service price list: everybody searches it, the owner adds and changes services. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class PriceListViewModel {

    private final ListServiceTypesHandler list;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Background background;

    private final ObservableList<ServiceTypeRow> services = FXCollections.observableArrayList();
    private final ObjectProperty<ServiceTypeRow> selected = new SimpleObjectProperty<>();
    private final StringProperty query = new SimpleStringProperty("");
    private final ReadOnlyBooleanWrapper mayManage = new ReadOnlyBooleanWrapper();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final StringProperty doneKey = new SimpleStringProperty();
    private final ReadOnlyObjectWrapper<EmptyList> empty = new ReadOnlyObjectWrapper<>();
    // Searches run in parallel as the user types; only the answer to the latest one is shown.
    private int latestLoad;

    public PriceListViewModel(
            ListServiceTypesHandler list, CurrentActor actor, AccessPolicy access, Background background) {
        this.list = list;
        this.actor = actor;
        this.access = access;
        this.background = background;
        query.addListener((observable, before, now) -> load());
    }

    public void load() {
        int load = ++latestLoad;
        String text = query.get();
        errorKey.set(null);
        background.run(
                () -> new Loaded(
                        text,
                        list.handle(new ListServiceTypes(text)),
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

    /** After the dialog saved a service: tells so and shows the list as stored. */
    public void saved() {
        doneKey.set(null);
        doneKey.set("priceList.saved");
        load();
    }

    /** Empties the search, which shows the whole list again. */
    public void clearSearch() {
        query.set("");
    }

    private void show(Loaded loaded) {
        mayManage.set(loaded.mayManage());
        String searched = loaded.query() == null ? "" : loaded.query().strip();
        empty.set(
                !loaded.services().isEmpty()
                        ? null
                        : searched.isEmpty() ? EmptyList.NOTHING_YET : EmptyList.notFound(searched));
        ServiceTypeRow before = selected.get();
        services.setAll(loaded.services());
        selected.set(
                before == null
                        ? null
                        : loaded.services().stream()
                                .filter(service -> service.id() == before.id())
                                .findFirst()
                                .orElse(null));
    }

    public ObservableList<ServiceTypeRow> services() {
        return services;
    }

    public ObjectProperty<ServiceTypeRow> selectedProperty() {
        return selected;
    }

    public BooleanBinding nothingSelected() {
        return selected.isNull();
    }

    /** Words to look for; the list follows each change. */
    public StringProperty queryProperty() {
        return query;
    }

    /** Whether the signed-in person may add and change services, known after the first load. */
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

    private record Loaded(String query, List<ServiceTypeRow> services, boolean mayManage) {}
}

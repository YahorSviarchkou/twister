package com.twister.desktop.reference;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.reference.AddServiceType;
import com.twister.workflow.reference.ChangeServiceType;
import com.twister.workflow.reference.ListServiceTypes;
import com.twister.workflow.reference.PriceListTestWorkflow;
import com.twister.workflow.reference.ServiceTypeRow;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class ServiceTypeDialogViewModelTest {

    private static final Locale RUSSIAN = Locale.forLanguageTag("ru-RU");

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final PriceListTestWorkflow workflow = new PriceListTestWorkflow(session);
    private final ServiceTypeDialogViewModel model = new ServiceTypeDialogViewModel(
            workflow.add, workflow.change, new DirectBackground(), new FxMessages(new StaticMessageSource(), RUSSIAN));

    @BeforeEach
    void ownerIsSignedIn() {
        session.actor = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));
    }

    @Test
    void tracksMissingFieldsInFormOrder() {
        assertThat(model.missingFieldsProperty().getValue())
                .containsExactly("serviceTypeDialog.name", "serviceTypeDialog.price");

        model.nameProperty().set("Brake check");
        model.priceProperty().set("0");

        assertThat(model.missingFieldsProperty().getValue()).isEmpty();
    }

    @Test
    void addsAServiceWithThePriceTypedInTheLanguage() {
        model.nameProperty().set("Замена цепи");
        model.priceProperty().set("1 300,50");

        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(model.stored()).isOne();
        assertThat(services())
                .containsExactly(new ServiceTypeRow(1, "Замена цепи", null, new Money(130_050), false, 0));
    }

    @Test
    void showsTheServiceAsTheLanguageWritesItAndStoresTheChange() {
        workflow.add.handle(new AddServiceType("Chain", "Old", new Money(1_245_000)));
        ServiceTypeRow chain = services().getFirst();

        model.edit(chain);

        // Russian groups digits with a no-break space.
        assertThat(model.priceProperty().get()).isEqualTo("12 450,00");
        assertThat(model.descriptionProperty().get()).isEqualTo("Old");

        model.descriptionProperty().set("");
        model.priceProperty().set("12 500");
        model.save();

        assertThat(model.savedProperty().get()).isTrue();
        assertThat(model.stored()).isEqualTo(chain.id());
        assertThat(services())
                .containsExactly(new ServiceTypeRow(chain.id(), "Chain", null, new Money(1_250_000), false, 1));
    }

    @Test
    void amountThatIsNoAmountStaysInTheDialog() {
        model.nameProperty().set("Chain");
        model.priceProperty().set("12,5,5");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("money.invalid");
        assertThat(model.savedProperty().get()).isFalse();
        assertThat(workflow.serviceTypes.count()).isZero();
    }

    @Test
    void refusalOfTheUseCaseIsShown() {
        model.nameProperty().set("Chain");

        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("serviceType.price.missing");

        session.actor = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        model.priceProperty().set("10");
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("access.denied");
        assertThat(model.savedProperty().get()).isFalse();
    }

    @Test
    void serviceWithoutAPriceOpensWithAnEmptyPrice() {
        model.edit(new ServiceTypeRow(3, "Imported", null, null, false, 0));

        assertThat(model.priceProperty().get()).isEmpty();
        assertThat(model.descriptionProperty().get()).isEmpty();
    }

    @Test
    void aChangeFromAnOutdatedListIsRefusedAndKeepsWhatIsTyped() {
        workflow.add.handle(new AddServiceType("Chain", null, new Money(30_00)));
        ServiceTypeRow seen = services().getFirst();
        workflow.change.handle(new ChangeServiceType(seen.id(), seen.version(), "Chain", null, new Money(35_00)));

        model.edit(seen);
        model.descriptionProperty().set("With a new pin");
        model.save();

        assertThat(model.errorKeyProperty().get()).isEqualTo("serviceType.stale");
        assertThat(model.savedProperty().get()).isFalse();
        assertThat(model.descriptionProperty().get()).isEqualTo("With a new pin");
        assertThat(services()).extracting(ServiceTypeRow::price).containsExactly(new Money(35_00));
    }

    private List<ServiceTypeRow> services() {
        return workflow.list.handle(new ListServiceTypes(null));
    }

    @Test
    void aDoubleClickAddsTheServiceOnce() {
        var held = new HeldBackground();
        var slow = new ServiceTypeDialogViewModel(
                workflow.add, workflow.change, held, new FxMessages(new StaticMessageSource(), RUSSIAN));
        slow.nameProperty().set("Hub service");
        slow.priceProperty().set("30");

        slow.save();
        slow.save();

        assertThat(held.waiting()).isOne();
        held.finishAll();
        assertThat(slow.savedProperty().get()).isTrue();
    }
}

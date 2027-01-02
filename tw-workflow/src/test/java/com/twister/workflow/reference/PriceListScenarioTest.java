package com.twister.workflow.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.reference.ServiceType;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import java.math.BigDecimal;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The owner keeps the service price list; prices go in and come out as {@link Money}. */
class PriceListScenarioTest {

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final PriceListTestWorkflow workflow = new PriceListTestWorkflow(session);

    @BeforeEach
    void ownerIsSignedIn() {
        session.actor = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));
    }

    @Test
    void ownerSetsUpThePriceListAndEveryoneLooksPricesUp() {
        long chain = workflow.add.handle(new AddServiceType("  Замена цепи ", null, new Money(45_000)));
        workflow.add.handle(new AddServiceType("Настройка тормозов", "V-brake и диск", new Money(35_000)));
        workflow.add.handle(new AddServiceType("Диагностика", "  ", Money.ZERO));

        session.actor = new Actor(UserId.newId(), "Pavel", Set.of(Role.MECHANIC));

        assertThat(workflow.list.handle(new ListServiceTypes(null)))
                .extracting(ServiceTypeRow::name)
                .containsExactly("Диагностика", "Замена цепи", "Настройка тормозов");
        assertThat(workflow.list.handle(new ListServiceTypes("ЦЕПИ")))
                .containsExactly(new ServiceTypeRow(chain, "Замена цепи", null, new Money(45_000), false, 0));
        // Every word must occur, in the name or the description.
        assertThat(workflow.list.handle(new ListServiceTypes("тормоз диск")))
                .extracting(ServiceTypeRow::name)
                .containsExactly("Настройка тормозов");
        assertThat(workflow.list.handle(new ListServiceTypes("тормоз цепь"))).isEmpty();
    }

    @Test
    void newPriceReplacesTheOldOneAndKeepsTheService() {
        long chain = workflow.add.handle(new AddServiceType("Chain", null, new Money(30_00)));

        workflow.change.handle(
                new ChangeServiceType(chain, 0, "Chain replacement", "With a new pin", new Money(32_50)));

        assertThat(workflow.list.handle(new ListServiceTypes("")))
                .containsExactly(
                        new ServiceTypeRow(chain, "Chain replacement", "With a new pin", new Money(32_50), false, 1));
        assertThat(workflow.serviceTypes.findById(chain).orElseThrow().getPrice())
                .isEqualByComparingTo(new BigDecimal("32.50"));
    }

    @Test
    void aChangeOfAServiceSomebodyElseChangedMeanwhileIsRefused() {
        long chain = workflow.add.handle(new AddServiceType("Chain", null, new Money(30_00)));
        long seen = workflow.list.handle(new ListServiceTypes("")).getFirst().version();
        workflow.change.handle(new ChangeServiceType(chain, seen, "Chain", null, new Money(35_00)));

        assertThatThrownBy(() -> workflow.change.handle(
                        new ChangeServiceType(chain, seen, "Chain", "With a new pin", new Money(30_00))))
                .isInstanceOf(StaleDataException.class)
                .hasFieldOrPropertyWithValue("messageKey", "serviceType.stale");

        assertThat(workflow.list.handle(new ListServiceTypes("")))
                .containsExactly(new ServiceTypeRow(chain, "Chain", null, new Money(35_00), false, seen + 1));
    }

    @Test
    void namesAreUniqueIgnoringCase() {
        long chain = workflow.add.handle(new AddServiceType("Замена цепи", null, new Money(45_000)));
        long brakes = workflow.add.handle(new AddServiceType("Тормоза", null, new Money(35_000)));

        assertThatThrownBy(() -> workflow.add.handle(new AddServiceType("ЗАМЕНА ЦЕПИ", null, new Money(1))))
                .isInstanceOf(DomainException.class)
                .extracting("messageKey")
                .isEqualTo("serviceType.name.taken");
        assertThatThrownBy(() ->
                        workflow.change.handle(new ChangeServiceType(brakes, 0, "замена цепи", null, new Money(1))))
                .extracting("messageKey")
                .isEqualTo("serviceType.name.taken");
        // A service may change the case of its own name.
        workflow.change.handle(new ChangeServiceType(chain, 0, "ЗАМЕНА ЦЕПИ", null, new Money(45_000)));

        assertThat(workflow.serviceTypes.count()).isEqualTo(2);
        assertThat(workflow.serviceTypes.findById(chain).orElseThrow().getName())
                .isEqualTo("ЗАМЕНА ЦЕПИ");
    }

    @Test
    void serviceNeedsANameAndAPrice() {
        assertThatThrownBy(() -> workflow.add.handle(new AddServiceType(" ", null, Money.ZERO)))
                .extracting("messageKey")
                .isEqualTo("serviceType.name.missing");
        assertThatThrownBy(() -> workflow.add.handle(new AddServiceType("Chain", null, null)))
                .extracting("messageKey")
                .isEqualTo("serviceType.price.missing");
        assertThat(workflow.serviceTypes.count()).isZero();
    }

    @Test
    void unknownServiceCannotChange() {
        assertThatThrownBy(() -> workflow.change.handle(new ChangeServiceType(7, 0, "Chain", null, Money.ZERO)))
                .isInstanceOf(NotFoundException.class)
                .extracting("messageKey")
                .isEqualTo("serviceType.notFound");
    }

    @Test
    void serviceStoredWithoutAPriceIsListedWithout() {
        workflow.serviceTypes.save(ServiceType.builder().name("Imported").build());

        assertThat(workflow.list.handle(new ListServiceTypes(null)))
                .singleElement()
                .extracting(ServiceTypeRow::price)
                .isNull();
    }

    @Test
    void aRetiredServiceLeavesTheListsUntilItIsOfferedAgain() {
        long chain = workflow.add.handle(new AddServiceType("Chain replacement", null, new Money(32_50)));

        workflow.retire.handle(new RetireServiceType(chain, true));

        assertThat(workflow.list.handle(new ListServiceTypes(""))).isEmpty();
        assertThat(workflow.list.handle(new ListServiceTypes("", true)))
                .containsExactly(new ServiceTypeRow(chain, "Chain replacement", null, new Money(32_50), true, 1));
        assertThatThrownBy(() -> workflow.add.handle(new AddServiceType("CHAIN replacement", null, new Money(1))))
                .hasFieldOrPropertyWithValue("messageKey", "serviceType.name.retired");

        workflow.retire.handle(new RetireServiceType(chain, false));
        assertThat(workflow.list.handle(new ListServiceTypes(""))).hasSize(1);
    }
}

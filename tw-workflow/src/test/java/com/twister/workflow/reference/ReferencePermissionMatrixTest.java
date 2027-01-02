package com.twister.workflow.reference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.Money;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareBrand;
import com.twister.workflow.stock.AddSpareType;
import com.twister.workflow.stock.ChangeSpare;
import com.twister.workflow.stock.ListSpareChoices;
import com.twister.workflow.stock.ListSpares;
import com.twister.workflow.stock.RetireSpare;
import com.twister.workflow.stock.StockTestWorkflow;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The price list and spare use cases against every role (tw-docs/adr/0010): everybody may look them up, only the
 * owner may change them. A denied change stores nothing.
 */
class ReferencePermissionMatrixTest {

    private static final Actor OWNER = new Actor(UserId.newId(), "Owner", Set.of(Role.OWNER));

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final PriceListTestWorkflow priceList = new PriceListTestWorkflow(session);
    private final StockTestWorkflow stock = new StockTestWorkflow(session);
    private long service;
    private long spare;

    /** Tries the use case on a service and a spare the owner added. */
    enum UseCase {
        LIST_SERVICE_TYPES(false, test -> test.priceList.list.handle(new ListServiceTypes(null))),
        ADD_SERVICE_TYPE(true, test -> test.priceList.add.handle(new AddServiceType("Brakes", null, Money.ZERO))),
        CHANGE_SERVICE_TYPE(
                true,
                test -> test.priceList.change.handle(
                        new ChangeServiceType(test.service, 0, "Chain", null, new Money(1)))),
        RETIRE_SERVICE_TYPE(true, test -> test.priceList.retire.handle(new RetireServiceType(test.service, true))),
        RETIRE_SPARE(true, test -> test.stock.retire.handle(new RetireSpare(test.spare, true))),
        LIST_SPARES(false, test -> test.stock.list.handle(new ListSpares(null))),
        LIST_SPARE_CHOICES(false, test -> test.stock.choices.handle(new ListSpareChoices())),
        ADD_SPARE(true, test -> test.stock.add.handle(new AddSpare("Pads", null, null, null, Money.ZERO, 1))),
        CHANGE_SPARE(
                true,
                test -> test.stock.change.handle(new ChangeSpare(
                        test.spare, 0, "Chain", null, null, null, new Money(1), new ChangeSpare.Count(2, 1)))),
        ADD_SPARE_TYPE(true, test -> test.stock.addType.handle(new AddSpareType("Chains"))),
        ADD_SPARE_BRAND(true, test -> test.stock.addBrand.handle(new AddSpareBrand("KMC")));

        private final boolean changes;
        private final Consumer<ReferencePermissionMatrixTest> action;

        UseCase(boolean changes, Consumer<ReferencePermissionMatrixTest> action) {
            this.changes = changes;
            this.action = action;
        }
    }

    static Stream<Arguments> matrix() {
        List<Arguments> rows = new ArrayList<>();
        for (UseCase useCase : UseCase.values()) {
            rows.add(Arguments.of(useCase, Role.OWNER, true));
            rows.add(Arguments.of(useCase, Role.FRONT_DESK, !useCase.changes));
            rows.add(Arguments.of(useCase, Role.MECHANIC, !useCase.changes));
        }
        return rows.stream();
    }

    @BeforeEach
    void ownerAddsAServiceAndASpare() {
        session.actor = OWNER;
        service = priceList.add.handle(new AddServiceType("Chain", null, Money.ZERO));
        spare = stock.add.handle(new AddSpare("Chain", null, null, null, Money.ZERO, 1));
    }

    @ParameterizedTest(name = "{0} by {1}: allowed {2}")
    @MethodSource("matrix")
    void actionIsAllowedOnlyForItsRoles(UseCase useCase, Role role, boolean allowed) {
        session.actor = new Actor(UserId.newId(), "Someone", Set.of(role));

        if (allowed) {
            assertThatCode(() -> useCase.action.accept(this)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> useCase.action.accept(this)).isInstanceOf(AccessDeniedException.class);
            assertThat(priceList.serviceTypes.findById(service).orElseThrow().getPrice())
                    .isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(stock.spares.findById(spare).orElseThrow().getWarehouseQuantity())
                    .isOne();
            assertThat(priceList.serviceTypes.findById(service).orElseThrow().isRetired())
                    .isFalse();
            assertThat(stock.spares.findById(spare).orElseThrow().isRetired()).isFalse();
            assertThat(priceList.serviceTypes.count() + stock.spares.count()).isEqualTo(2);
            assertThat(stock.types.count() + stock.brands.count()).isZero();
        }
    }
}

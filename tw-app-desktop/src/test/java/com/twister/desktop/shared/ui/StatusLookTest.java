package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemStatus;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class StatusLookTest {

    @Test
    void mapsTheOrderStatusesToTheFamiliesOfTheDesign() {
        Map<OrderStatus, StatusFamily> families = Arrays.stream(OrderStatus.values())
                .collect(Collectors.toMap(
                        Function.identity(), status -> StatusLook.of(status).family()));

        assertThat(families)
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        OrderStatus.ACCEPTED, StatusFamily.NEUTRAL,
                        OrderStatus.DIAGNOSIS, StatusFamily.VIOLET,
                        OrderStatus.APPROVAL, StatusFamily.AMBER,
                        OrderStatus.IN_PROGRESS, StatusFamily.BLUE,
                        OrderStatus.WAITING_FOR_PARTS, StatusFamily.AMBER,
                        OrderStatus.READY, StatusFamily.GREEN,
                        OrderStatus.HANDED_OVER, StatusFamily.GRAPHITE,
                        OrderStatus.CANCELLED, StatusFamily.RED));
    }

    // Two statuses of one family differ by their icon, so they are told apart without reading.
    @Test
    void everyStatusHasItsOwnIcon() {
        assertThat(Arrays.stream(OrderStatus.values())
                        .map(status -> StatusLook.of(status).icon())
                        .filter(Objects::nonNull)
                        .distinct())
                .hasSize(OrderStatus.values().length);
    }

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void theTextIsTheKeyOfTheStatus(OrderStatus status) {
        assertThat(StatusLook.of(status).messageKey()).isEqualTo("order.status." + status.name());
    }

    // A work item reads like the order in the same situation: waiting for parts is amber in both.
    @Test
    void mapsTheWorkItemStatusesLikeTheOrderStatusesOfTheSameMeaning() {
        Map<WorkItemStatus, StatusFamily> families = Arrays.stream(WorkItemStatus.values())
                .collect(Collectors.toMap(
                        Function.identity(), status -> StatusLook.of(status).family()));

        assertThat(families)
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        WorkItemStatus.CREATED, StatusFamily.NEUTRAL,
                        WorkItemStatus.WAITING_FOR_PARTS,
                                StatusLook.of(OrderStatus.WAITING_FOR_PARTS).family(),
                        WorkItemStatus.IN_PROGRESS,
                                StatusLook.of(OrderStatus.IN_PROGRESS).family(),
                        WorkItemStatus.DONE, StatusFamily.GREEN,
                        WorkItemStatus.CANCELLED,
                                StatusLook.of(OrderStatus.CANCELLED).family(),
                        WorkItemStatus.PROPOSED,
                                StatusLook.of(OrderStatus.APPROVAL).family(),
                        WorkItemStatus.DECLINED,
                                StatusLook.of(OrderStatus.CANCELLED).family()));
        assertThat(Arrays.stream(WorkItemStatus.values())
                        .map(status -> StatusLook.of(status).icon())
                        .distinct())
                .hasSize(WorkItemStatus.values().length);
    }

    @ParameterizedTest
    @EnumSource(WorkItemStatus.class)
    void theTextOfAWorkItemIsTheKeyOfItsStatus(WorkItemStatus status) {
        assertThat(StatusLook.of(status).messageKey()).isEqualTo("workItem.status." + status.name());
    }

    @ParameterizedTest
    @EnumSource(StatusFamily.class)
    void theStylesheetColoursEveryFamily(StatusFamily family) throws IOException {
        assertThat(stylesheet()).contains("." + family.styleClass() + " {");
    }

    private static String stylesheet() throws IOException {
        try (InputStream in = StatusLookTest.class.getResourceAsStream("/styles/twister.css")) {
            assertThat(in).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}

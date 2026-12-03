package com.whistlestop.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.whistlestop.entity.OrderStatus.ACCEPTED;
import static com.whistlestop.entity.OrderStatus.CANCELLED;
import static com.whistlestop.entity.OrderStatus.COLLECTED;
import static com.whistlestop.entity.OrderStatus.NEW;
import static com.whistlestop.entity.OrderStatus.PREPARING;
import static com.whistlestop.entity.OrderStatus.READY;
import static org.assertj.core.api.Assertions.assertThat;

/** Checks every one of the 36 possible moves against the lifecycle as written in the README. */
class OrderStatusTest {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            NEW, EnumSet.of(ACCEPTED, CANCELLED),
            ACCEPTED, EnumSet.of(PREPARING, CANCELLED),
            PREPARING, EnumSet.of(READY, CANCELLED),
            READY, EnumSet.of(COLLECTED, CANCELLED),
            COLLECTED, EnumSet.noneOf(OrderStatus.class),
            CANCELLED, EnumSet.noneOf(OrderStatus.class));

    @ParameterizedTest
    @EnumSource(OrderStatus.class)
    void allowsExactlyTheDocumentedMoves(OrderStatus from) {
        for (OrderStatus to : OrderStatus.values()) {
            assertThat(from.canMoveTo(to))
                    .as("%s -> %s", from, to)
                    .isEqualTo(ALLOWED.get(from).contains(to));
        }
        assertThat(from.allowedNext()).isEqualTo(ALLOWED.get(from));
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"NEW", "ACCEPTED", "PREPARING", "READY"})
    void everyActiveStatusCanBeCancelled(OrderStatus status) {
        assertThat(status.canMoveTo(CANCELLED)).isTrue();
        assertThat(status.isFinal()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"COLLECTED", "CANCELLED"})
    void finalStatusesCannotMoveAnywhere(OrderStatus status) {
        assertThat(status.isFinal()).isTrue();
        assertThat(Arrays.stream(OrderStatus.values()).noneMatch(status::canMoveTo)).isTrue();
    }

    @Test
    void anOrderCanBeWalkedFromNewToCollected() {
        OrderStatus status = NEW;
        for (OrderStatus next : new OrderStatus[] {ACCEPTED, PREPARING, READY, COLLECTED}) {
            assertThat(status.canMoveTo(next)).as("%s -> %s", status, next).isTrue();
            status = next;
        }
        assertThat(status.isFinal()).isTrue();
    }

    @Test
    void activeStatusesAreTheNonFinalOnesInWorkflowOrder() {
        assertThat(OrderStatus.ACTIVE).containsExactly(NEW, ACCEPTED, PREPARING, READY);
    }

    @Test
    void noStatusIsAValidTarget() {
        assertThat(NEW.canMoveTo(null)).isFalse();
    }
}

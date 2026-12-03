package com.whistlestop.service;

import com.whistlestop.entity.Order;
import com.whistlestop.entity.OrderStatus;
import com.whistlestop.exception.InvalidOrderStatusException;
import com.whistlestop.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffServiceTest {

    private static final ZoneId UK = ZoneId.of("Europe/London");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 5, 1, 12, 0);
    private static final long AUTO_CANCEL_MINUTES = 15;

    @Mock OrderRepository orderRepository;
    @Mock OrderService orderService;

    private StaffService staffService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(UK).toInstant(), UK);
        staffService = new StaffService(orderRepository, orderService, clock, AUTO_CANCEL_MINUTES);
    }

    private static Order order(long id, OrderStatus status) {
        Order order = new Order(null, "Guest", status, BigDecimal.TEN, false);
        order.setId(id);
        return order;
    }

    // ── dashboard lists ───────────────────────────────────────────────────────

    @Test
    void activeOrdersAreTheLiveStatusesNewestFirst() {
        List<Order> active = List.of(order(1, OrderStatus.NEW));
        when(orderRepository.findByStatusInOrderByOrderTimeDesc(OrderStatus.ACTIVE)).thenReturn(active);

        assertThat(staffService.getActiveOrders()).isEqualTo(active);
    }

    @Test
    void archiveListsFinishedOrders() {
        List<Order> archived = List.of(order(1, OrderStatus.COLLECTED));
        when(orderRepository.findByArchivedTrueOrderByOrderTimeDesc()).thenReturn(archived);

        assertThat(staffService.getArchivedOrders()).isEqualTo(archived);
    }

    // ── status changes ────────────────────────────────────────────────────────

    @Test
    void dashboardStatusChangesGoThroughTheOrderService() {
        // One code path for every status change: lifecycle checks, archiving and loyalty stamps
        // are the same whether the change comes from the dashboard or the order API.
        Order collected = order(1, OrderStatus.COLLECTED);
        when(orderService.updateOrderStatus(1L, OrderStatus.COLLECTED)).thenReturn(collected);

        assertThat(staffService.updateOrderStatus(1L, OrderStatus.COLLECTED)).isSameAs(collected);
    }

    // ── auto-cancel ───────────────────────────────────────────────────────────

    @Test
    void autoCancelLooksForNewAndAcceptedOrdersUnchangedSinceTheCutoff() {
        when(orderRepository.findByStatusInAndLastStatusChangeBefore(any(), any())).thenReturn(List.of());

        staffService.autoCancel();

        verify(orderRepository).findByStatusInAndLastStatusChangeBefore(
                List.of(OrderStatus.NEW, OrderStatus.ACCEPTED), NOW.minusMinutes(AUTO_CANCEL_MINUTES));
        verify(orderService, never()).updateOrderStatus(anyLong(), any());
    }

    @Test
    void autoCancelCancelsEveryOverdueOrder() {
        when(orderRepository.findByStatusInAndLastStatusChangeBefore(any(), any()))
                .thenReturn(List.of(order(1, OrderStatus.NEW), order(2, OrderStatus.ACCEPTED)));

        staffService.autoCancel();

        verify(orderService).updateOrderStatus(1L, OrderStatus.CANCELLED);
        verify(orderService).updateOrderStatus(2L, OrderStatus.CANCELLED);
    }

    @Test
    void orderThatStaffMovedOnMeanwhileDoesNotStopTheSweep() {
        when(orderRepository.findByStatusInAndLastStatusChangeBefore(any(), any()))
                .thenReturn(List.of(order(1, OrderStatus.NEW), order(2, OrderStatus.NEW)));
        when(orderService.updateOrderStatus(eq(1L), eq(OrderStatus.CANCELLED)))
                .thenThrow(new InvalidOrderStatusException(OrderStatus.COLLECTED, OrderStatus.CANCELLED));
        when(orderService.updateOrderStatus(eq(2L), eq(OrderStatus.CANCELLED)))
                .thenReturn(order(2, OrderStatus.CANCELLED));

        staffService.autoCancel();

        verify(orderService).updateOrderStatus(2L, OrderStatus.CANCELLED);
    }
}

package com.whistlestop.service;

import com.whistlestop.entity.Order;
import com.whistlestop.entity.OrderStatus;
import com.whistlestop.exception.InvalidOrderStatusException;
import com.whistlestop.exception.OrderNotFoundException;
import com.whistlestop.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** The staff dashboard's view of orders, and the job that cancels orders nobody has dealt with. */
@Service
public class StaffService {

    private static final Logger log = LoggerFactory.getLogger(StaffService.class);

    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final Clock clock;
    private final long autoCancelMinutes;

    public StaffService(OrderRepository orderRepository,
                        OrderService orderService,
                        Clock clock,
                        @Value("${order.autocancel.minutes}") long autoCancelMinutes) {
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.clock = clock;
        this.autoCancelMinutes = autoCancelMinutes;
    }

    /** Live orders for the main dashboard, newest first. */
    public List<Order> getActiveOrders() {
        return orderRepository.findByStatusInOrderByOrderTimeDesc(OrderStatus.ACTIVE);
    }

    /** Collected and cancelled orders, newest first. */
    public List<Order> getArchivedOrders() {
        return orderRepository.findByArchivedTrueOrderByOrderTimeDesc();
    }

    /**
     * Changes an order's status from a dashboard button. This goes through the same method as
     * the order API, so the lifecycle rules, archiving and loyalty stamps are the same.
     */
    public Order updateOrderStatus(Long orderId, OrderStatus newStatus) {
        return orderService.updateOrderStatus(orderId, newStatus);
    }

    /**
     * Every minute, cancels orders that have sat in NEW or ACCEPTED for longer than
     * {@code order.autocancel.minutes}, so the queue does not fill up with abandoned orders.
     */
    @Scheduled(fixedRate = 60_000)
    public void autoCancel() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusMinutes(autoCancelMinutes);
        List<Order> overdueOrders = orderRepository.findByStatusInAndLastStatusChangeBefore(
                List.of(OrderStatus.NEW, OrderStatus.ACCEPTED), cutoff);

        for (Order order : overdueOrders) {
            try {
                orderService.updateOrderStatus(order.getId(), OrderStatus.CANCELLED);
                log.info("Auto-cancelled order {} after {} minutes without progress", order.getId(), autoCancelMinutes);
            } catch (InvalidOrderStatusException | OrderNotFoundException e) {
                // Staff changed or removed the order after it was selected; nothing to cancel.
                log.debug("Skipped auto-cancel for order {}: {}", order.getId(), e.getMessage());
            }
        }
    }
}

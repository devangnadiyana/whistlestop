package com.example.demo.service;

import com.example.demo.entity.Order;
import com.example.demo.entity.OrderStatus;
import com.example.demo.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class StaffService {

    @Autowired
    private OrderRepository orderRepository;

    // Shared staff workflow for the dashboard buttons: each status can only move to the next valid stage.
    private static final Map<OrderStatus, List<OrderStatus>> ALLOWED_TRANSITIONS = Map.of(
            OrderStatus.NEW, List.of(OrderStatus.ACCEPTED, OrderStatus.CANCELLED),
            OrderStatus.ACCEPTED, List.of(OrderStatus.PREPARING, OrderStatus.CANCELLED),
            OrderStatus.PREPARING, List.of(OrderStatus.READY, OrderStatus.CANCELLED),
            OrderStatus.READY, List.of(OrderStatus.COLLECTED, OrderStatus.CANCELLED),
            OrderStatus.COLLECTED, List.of(),
            OrderStatus.CANCELLED, List.of()
    );

    public List<Order> getActiveOrders() {
        // Only live orders are shown on the main staff dashboard, newest first.
        return orderRepository.findByStatusInOrderByOrderTimeDesc(
                List.of(OrderStatus.NEW, OrderStatus.ACCEPTED, OrderStatus.PREPARING, OrderStatus.READY)
        );
    }

    public List<Order> getArchivedOrders() {
        return orderRepository.findByArchivedTrueOrderByOrderTimeDesc();
    }

    public Order updateOrderStatus(Long orderId, OrderStatus newStatus) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found with id: " + orderId));

        OrderStatus currentStatus = order.getStatus();

        // Archived orders are finished, so staff should not be able to move them back into the live queue.
        if (order.isArchived()) {
            throw new RuntimeException("Archived orders cannot be updated");
        }

        if (currentStatus == newStatus) {
            return order;
        }

        List<OrderStatus> allowedNextStatuses = ALLOWED_TRANSITIONS.get(currentStatus);
        // Validate the requested dashboard action before writing the new status to MySQL.
        if (allowedNextStatuses == null || !allowedNextStatuses.contains(newStatus)) {
            throw new RuntimeException(
                    "Invalid status transition: " + currentStatus + " -> " + newStatus
            );
        }

        order.setStatus(newStatus);
        order.setLastStatusChange(LocalDateTime.now());

        // Collected and cancelled orders leave the active dashboard and move into the archive view.
        if (newStatus == OrderStatus.COLLECTED || newStatus == OrderStatus.CANCELLED) {
            order.setArchived(true);
        }

        return orderRepository.save(order);
    }

    @Scheduled(fixedRate = 60000)
    public void autoCancel() {
        // Check for orders that stayed unattended for too long, so the queue does not keep stale orders.
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(15);

        List<Order> overdueOrders = orderRepository.findByStatusInAndLastStatusChangeBefore(
                List.of(OrderStatus.NEW, OrderStatus.ACCEPTED),
                cutoff
        );

        for (Order order : overdueOrders) {
            order.setStatus(OrderStatus.CANCELLED);
            order.setArchived(true);
        }

        orderRepository.saveAll(overdueOrders);
    }
}
package com.whistlestop.controller;

import com.whistlestop.entity.Order;
import com.whistlestop.entity.OrderStatus;
import com.whistlestop.service.StaffService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/staff")
public class StaffController {

    @Autowired
    private StaffService staffService;

    // GET all active orders for the main dashboard. The React staff page polls this endpoint.
    @GetMapping("/orders")
    public ResponseEntity<List<Order>> getActiveOrders() {
        return ResponseEntity.ok(staffService.getActiveOrders());
    }

    // GET all archived orders for the archive dashboard
    @GetMapping("/orders/archive")
    public ResponseEntity<List<Order>> getArchivedOrders() {
        return ResponseEntity.ok(staffService.getArchivedOrders());
    }

    // PATCH update the status of a specific order.
    // The query parameter comes from the staff dashboard button that was clicked.
    // Valid statuses: NEW, ACCEPTED, PREPARING, READY, COLLECTED, CANCELLED
    @PatchMapping("/orders/{id}/status")
    public ResponseEntity<Order> updateOrderStatus(
            @PathVariable Long id,
            @RequestParam OrderStatus status) {
        Order updated = staffService.updateOrderStatus(id, status);
        return ResponseEntity.ok(updated);
    }
}
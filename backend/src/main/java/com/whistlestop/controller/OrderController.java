package com.whistlestop.controller;

import com.whistlestop.auth.CurrentUser;
import com.whistlestop.dto.PlaceOrderRequest;
import com.whistlestop.dto.UpdateStatusRequest;
import com.whistlestop.entity.Order;
import com.whistlestop.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

/**
 * Order endpoints. Errors come back as JSON with a status code (see ApiExceptionHandler):
 * 400 for a bad request, 404 for an unknown order or menu item, 409 for a move the order
 * lifecycle does not allow or a drink that is unavailable.
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /** Places an order. With a customer's JWT it is linked to their account; without one it is a guest order. */
    @PostMapping("/order")
    public ResponseEntity<Order> placeOrder(@Valid @RequestBody PlaceOrderRequest request) {
        Order order = orderService.placeOrder(
                CurrentUser.get().orElse(null),
                request.getGuestName(),
                request.getMenuItemIds(),
                request.getSizes(),
                request.getQuantities(),
                request.getPickupTime());
        return ResponseEntity.created(URI.create("/api/orders/" + order.getId())).body(order);
    }

    /** The logged-in customer's order history. 401 without a valid token. */
    @GetMapping("/mine")
    public ResponseEntity<List<Order>> getMyOrders() {
        return CurrentUser.get()
                .map(customer -> ResponseEntity.ok(orderService.getOrdersForCustomer(customer)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.UNAUTHORIZED).build());
    }

    /** Orders staff still have to deal with: NEW, ACCEPTED, PREPARING and READY. */
    @GetMapping("/staff/active")
    public ResponseEntity<List<Order>> getActiveOrders() {
        return ResponseEntity.ok(orderService.getActiveOrders());
    }

    /** One order. The customer's progress page polls this to show the latest status. */
    @GetMapping("/{orderId}")
    public ResponseEntity<Order> getOrder(@PathVariable Long orderId) {
        return ResponseEntity.ok(orderService.getOrderById(orderId));
    }

    /** Moves an order to a new status if the lifecycle allows it. */
    @PutMapping("/{orderId}/status")
    public ResponseEntity<Order> updateStatus(@PathVariable Long orderId,
                                              @Valid @RequestBody UpdateStatusRequest request) {
        return ResponseEntity.ok(orderService.updateOrderStatus(orderId, request.getNewStatus()));
    }
}

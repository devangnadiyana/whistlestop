package com.whistlestop.dto;

import com.whistlestop.entity.OrderStatus;
import jakarta.validation.constraints.NotNull;

/** Body of {@code PUT /api/orders/{orderId}/status}, for example {@code {"newStatus": "ACCEPTED"}}. */
public class UpdateStatusRequest {

    @NotNull
    private OrderStatus newStatus;

    public OrderStatus getNewStatus() {
        return newStatus;
    }

    public void setNewStatus(OrderStatus newStatus) {
        this.newStatus = newStatus;
    }
}
